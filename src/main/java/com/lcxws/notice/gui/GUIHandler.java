package com.lcxws.notice.gui;

import com.lcxws.notice.NoticePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 公告 GUI 处理器
 * <p>
 * 布局（9 × 3 = 27 格）：
 * 第一行 slot 0 = 公告纸（名称 = 公告内容 + 随机目标格提示），slot 1~8 留空用于放置纸张
 * 第二行（slot 9~17）= 灰色玻璃板装饰
 * 第三行 slot 20 = 红色羊毛（拒绝退出），slot 22 = 绿色羊毛（同意进入），其余玻璃板
 * <p>
 * 防作弊：公告纸通过 PDC 存储本次会话的随机 nonce 与目标槽位，点击同意时双重校验。
 */
public class GUIHandler {

    private static final int SIZE = 27;
    /** 目标格（第2~9格） -> 槽位索引 1~8 */
    private static final int MIN_TARGET_COLUMN = 2;
    private static final int MAX_TARGET_COLUMN = 9;
    private static final int RED_SLOT = 20;
    private static final int GREEN_SLOT = 22;

    private final NoticePlugin plugin;
    private final NamespacedKey paperKey;
    private final NamespacedKey targetKey;
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacySection();

    /** 玩家 -> 当前公告 GUI 会话 */
    private final Map<UUID, GuiSession> sessions = new ConcurrentHashMap<>();
    /** 玩家 -> 待执行的"关闭后重新打开"任务（防止 Esc 关闭绕过验证） */
    private final Map<UUID, BukkitTask> reopenTasks = new ConcurrentHashMap<>();

    /** 一次 GUI 会话：GUI 容器、目标槽位索引（0~8）、目标列数（1~9，用于提示文案）、防伪随机数 */
    public record GuiSession(Inventory inventory, int targetSlot, int targetColumn, int nonce) {
    }

    public GUIHandler(NoticePlugin plugin) {
        this.plugin = plugin;
        this.paperKey = new NamespacedKey(plugin, "notice_paper");
        this.targetKey = new NamespacedKey(plugin, "notice_target");
    }

    public GuiSession getSession(UUID id) {
        return sessions.get(id);
    }

    /** 创建并打开公告 GUI（若玩家已在 GUI 中则忽略） */
    public void openGui(Player p) {
        UUID id = p.getUniqueId();
        if (sessions.containsKey(id)) {
            return;
        }
        // 随机目标格：第 2~9 格，对应槽位索引 1~8（纸张默认放在 slot 0）
        int targetColumn = ThreadLocalRandom.current().nextInt(MIN_TARGET_COLUMN, MAX_TARGET_COLUMN + 1);
        int targetSlot = targetColumn - 1;
        // 每次会话随机 nonce，用于 PDC 校验防伪造
        int nonce = ThreadLocalRandom.current().nextInt(100_000_000, 999_999_999);

        Inventory inv = Bukkit.createInventory(null, SIZE, legacy.deserialize("§0§l公告确认"));
        GuiSession session = new GuiSession(inv, targetSlot, targetColumn, nonce);

        for (int i = 0; i < SIZE; i++) {
            if (i == 0) {
                inv.setItem(i, createPaper(session));
            } else if (i <= 8) {
                // 第一行其余槽位（1~8）保持空格，供玩家放置公告纸
                inv.setItem(i, null);
            } else if (i == RED_SLOT) {
                inv.setItem(i, wool(Material.RED_WOOL, "§c§l拒绝退出", "§7点击后立即退出服务器"));
            } else if (i == GREEN_SLOT) {
                inv.setItem(i, wool(Material.GREEN_WOOL, "§a§l同意进入", "§7将公告纸放到指定位置后点击此处"));
            } else {
                inv.setItem(i, glass());
            }
        }

        sessions.put(id, session);
        p.openInventory(inv);
    }

    /** 生成公告纸：displayName 支持多行（内容 + 随机目标提示），PDC 写入 nonce 与目标槽位 */
    private ItemStack createPaper(GuiSession session) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        String name = plugin.getNoticeManager().getContent()
                + "\n§6请将这张纸放在第一行的第 " + session.targetColumn() + " 格";
        meta.displayName(legacy.deserialize(name));
        meta.lore(List.of(legacy.deserialize("§7按名称提示移动纸张，再点击绿色羊毛同意")));
        meta.getPersistentDataContainer().set(paperKey, PersistentDataType.INTEGER, session.nonce());
        meta.getPersistentDataContainer().set(targetKey, PersistentDataType.INTEGER, session.targetSlot());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack wool(Material material, String name, String lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(legacy.deserialize(name));
        if (lore != null) {
            meta.lore(List.of(legacy.deserialize(lore)));
        }
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack glass() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(" "));
        item.setItemMeta(meta);
        return item;
    }

    /**
     * 公告 GUI 内点击处理（其余情况一律取消）
     * 合法操作仅两种：拿起第一行中的公告纸、把手上公告纸放到第一行空格子
     */
    public void onClick(Player p, InventoryClickEvent event) {
        GuiSession session = sessions.get(p.getUniqueId());
        if (session == null) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        // 防御：仅处理本插件会话对应的 GUI 容器，防止其他插件/模组打开的界面被误判
        if (top != session.inventory()) {
            return;
        }
        // 点击玩家背包区域：取消（防止公告纸通过交换/放置进入玩家背包）
        if (event.getClickedInventory() != top) {
            event.setCancelled(true);
            return;
        }
        // 默认全部取消，仅按决策放行
        event.setCancelled(true);

        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();

        // 用 InventoryAction（Paper 与 Mohist 分叉一致）判断"拿起/放置"动作，保证跨端兼容
        InventoryAction action = event.getAction();
        boolean isPickupOrPlace = action == InventoryAction.PICKUP_ALL
                || action == InventoryAction.PICKUP_SOME
                || action == InventoryAction.PICKUP_HALF
                || action == InventoryAction.PICKUP_ONE
                || action == InventoryAction.PLACE_ALL
                || action == InventoryAction.PLACE_SOME
                || action == InventoryAction.PLACE_ONE;

        ClickDecision decision = ClickLogic.decide(
                isPickupOrPlace,
                event.getRawSlot(),
                cursor.isEmpty(),
                isNoticePaper(cursor),
                current == null || current.isEmpty(),
                isNoticePaper(current),
                current != null && current.getType() == Material.GREEN_WOOL,
                current != null && current.getType() == Material.RED_WOOL);

        switch (decision) {
            case PICKUP:
            case PLACE:
                event.setCancelled(false); // 放行：拿起/放下纸张
                break;
            case CHECK_GREEN:
                validateAndAccept(p, session, top);
                break;
            case CHECK_RED:
                refuse(p);
                break;
            case DENY:
            default:
                // 保持取消
                break;
        }
    }

    /** 点击绿色羊毛：校验目标槽位是否恰好为该会话的公告纸 */
    private void validateAndAccept(Player p, GuiSession session, Inventory top) {
        ItemStack paper = top.getItem(session.targetSlot());
        if (isCurrentPaper(paper, session)) {
            // 校验通过：清除公告纸
            top.setItem(session.targetSlot(), null);
            // 标记已同意（解除一切限制）；关闭事件（onClose）负责清理会话与残留
            plugin.getNoticeManager().markAgreed(p.getUniqueId());
            p.closeInventory();
            // 提示音 + 提示信息
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
            p.sendTitle("§a§l已同意公告", "§e欢迎加入服务器，祝你游戏愉快！", 10, 40, 10);
            p.sendMessage("§a你已同意服务器公告，可以开始游戏了。");
        } else {
            // 校验不通过：提示，不关闭 GUI
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 0.8f);
            if (isNoticePaper(paper)) {
                // 目标是公告纸但不是本会话的纸（旧会话残留）：明确提示防混淆
                p.sendMessage("§c这张公告纸已失效，请使用当前弹出界面中的新公告纸！");
            } else {
                p.sendMessage("§c你还没有把公告纸放到正确的位置！请将公告纸放到第一行第 "
                        + session.targetColumn() + " 格后再点击同意。");
            }
        }
    }

    /** 点击红色羊毛：直接踢出 */
    private void refuse(Player p) {
        p.kickPlayer("你拒绝了服务器公告");
    }

    /**
     * 关闭 GUI 后的统一处理（成功关闭 / Esc 关闭 / 强制刷新关闭 / 踢出时都会走到这里）
     * <p>
     * 1. 移除会话并取消待执行的重开任务；
     * 2. 调度 1 tick 后的残留清理：玩家把公告纸拿在光标上关闭界面时，服务端会把光标物品
     *    归还到玩家背包（NMS removed() 在关闭事件之后执行），1 tick 后再扫描背包清除残留公告纸；
     * 3. 未同意玩家 1 tick 后强制重开 GUI（Esc 无法绕过验证）。
     */
    public void onClose(Player p) {
        UUID id = p.getUniqueId();
        GuiSession removed = sessions.remove(id);
        BukkitTask old = reopenTasks.remove(id);
        if (old != null) {
            old.cancel();
        }
        if (removed == null) {
            return; // 非公告 GUI 的关闭事件，不做任何处理
        }
        // 1 tick 后清除玩家背包/副手中的残留公告纸（防止纸被带入玩家物品栏）
        new BukkitRunnable() {
            @Override
            public void run() {
                cleanPaperFromPlayer(p);
            }
        }.runTaskLater(plugin, 1L);
        if (!plugin.getNoticeManager().isPending(id) || !p.isOnline()) {
            return;
        }
        // 未同意：强制重开
        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                reopenTasks.remove(id);
                if (!p.isOnline() || !plugin.getNoticeManager().isPending(id)) {
                    return;
                }
                if (sessions.containsKey(id)) {
                    return; // 已被重新打开（如 /notice 强制刷新场景），跳过
                }
                openGui(p);
            }
        }.runTaskLater(plugin, 1L);
        reopenTasks.put(id, task);
    }

    /** 安静关闭 GUI，用于强制刷新（/notice set、/notice all）：关闭后由调用方立即重新打开 */
    public void closeQuietly(Player p) {
        UUID id = p.getUniqueId();
        p.closeInventory(); // onClose 会统一处理会话清理、残留清理与重开任务
        BukkitTask task = reopenTasks.remove(id);
        if (task != null) {
            task.cancel(); // 取消 onClose 刚调度的重开（调用方会立即重新打开）
        }
        sessions.remove(id); // 幂等清理
    }

    /** 彻底清理玩家会话与重开任务（退服/插件卸载时） */
    public void destroy(UUID id) {
        BukkitTask task = reopenTasks.remove(id);
        if (task != null) {
            task.cancel();
        }
        sessions.remove(id);
    }

    /** 清除玩家背包（含副手）中的全部残留公告纸，确保公告纸永远不会留在玩家物品栏中 */
    private void cleanPaperFromPlayer(Player p) {
        if (!p.isOnline()) {
            return;
        }
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isNoticePaper(inv.getItem(i))) {
                inv.setItem(i, null);
            }
        }
        if (isNoticePaper(p.getInventory().getItemInOffHand())) {
            p.getInventory().setItemInOffHand(null);
        }
    }

    /** 是否为插件生成的公告纸（PDC 含 nonce 标记） */
    private boolean isNoticePaper(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(paperKey, PersistentDataType.INTEGER);
    }

    /** 是否为当前会话的公告纸：PDC 中的 nonce 与目标槽位必须完全匹配，防止用普通纸/旧纸作弊 */
    private boolean isCurrentPaper(ItemStack item, GuiSession session) {
        if (item == null || item.getType() != Material.PAPER || !item.hasItemMeta()) {
            return false;
        }
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        Integer nonce = pdc.get(paperKey, PersistentDataType.INTEGER);
        Integer target = pdc.get(targetKey, PersistentDataType.INTEGER);
        return nonce != null && nonce.equals(session.nonce())
                && target != null && target.equals(session.targetSlot());
    }
}
