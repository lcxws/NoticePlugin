package com.lcxws.notice.listener;

import com.lcxws.notice.NoticePlugin;
import com.lcxws.notice.gui.GUIHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.UUID;

/**
 * 玩家事件监听
 * <p>
 * 未同意公告（pending）的玩家：禁止移动、聊天、交互、伤害、命令、破坏、拾取、丢弃等，
 * 唯一例外是 /notice 相关命令与公告 GUI 本身。
 */
public class PlayerListener implements Listener {

    private final NoticePlugin plugin;

    public PlayerListener(NoticePlugin plugin) {
        this.plugin = plugin;
    }

    private boolean pending(Player p) {
        return plugin.getNoticeManager().isPending(p.getUniqueId());
    }

    /** 入服：若未同意当前版本公告，标记限制状态并延迟 2 tick 弹出 GUI（等客户端就绪） */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (!plugin.getNoticeManager().needsVerification(p)) {
            return;
        }
        plugin.getNoticeManager().markPending(p.getUniqueId());
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!p.isOnline() || !plugin.getNoticeManager().isPending(p.getUniqueId())) {
                    return;
                }
                plugin.getGuiHandler().openGui(p);
                p.sendTitle("§6§l请先确认服务器公告", "§e将公告纸放到指定位置后点击同意羊毛", 10, 60, 10);
            }
        }.runTaskLater(plugin, 2L);
    }

    /** 退服：从未同意集合移除并清理 GUI 会话 */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        plugin.getNoticeManager().removePending(id);
        plugin.getGuiHandler().destroy(id);
    }

    /** 公告 GUI 点击（拾取/放置纸张、同意/拒绝等） */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) {
            return;
        }
        plugin.getGuiHandler().onClick(p, event);
    }

    /** 拖动：仅取消公告 GUI 内的拖动（不影响其他界面） */
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) {
            return;
        }
        GUIHandler.GuiSession session = plugin.getGuiHandler().getSession(p.getUniqueId());
        if (session != null && session.inventory().equals(event.getView().getTopInventory())) {
            event.setCancelled(true);
        }
    }

    /** 关闭公告 GUI（Esc 等）：未同意则 1 tick 后强制重开 */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player p)) {
            return;
        }
        plugin.getGuiHandler().onClose(p);
    }

    /** 未同意玩家：禁止打开公告 GUI 以外的任何界面 */
    @EventHandler
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player p) || !pending(p)) {
            return;
        }
        GUIHandler.GuiSession session = plugin.getGuiHandler().getSession(p.getUniqueId());
        if (session != null && session.inventory().equals(event.getInventory())) {
            return; // 允许打开公告 GUI 本身
        }
        event.setCancelled(true);
    }

    /** 未同意玩家：冻结移动 */
    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (!pending(event.getPlayer())) {
            return;
        }
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockY() != event.getTo().getBlockY()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
            event.setCancelled(true);
        }
    }

    /** 未同意玩家：禁止聊天 */
    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§c请先同意服务器公告后再聊天！");
        }
    }

    /** 未同意玩家：禁止命令（/notice 相关除外） */
    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (!pending(p)) {
            return;
        }
        String msg = event.getMessage().toLowerCase();
        if (msg.equals("/notice") || msg.startsWith("/notice ")) {
            return; // 允许查看公告命令
        }
        event.setCancelled(true);
        p.sendMessage("§c请先同意服务器公告后才能使用命令！");
    }

    /** 未同意玩家：禁止与世界交互（点击方块/空气/物品） */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** 未同意玩家：禁止与实体交互 */
    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** 未同意玩家：禁止受伤与攻击 */
    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && pending(p)) {
            event.setCancelled(true);
            return;
        }
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            if (byEntity.getDamager() instanceof Player p && pending(p)) {
                event.setCancelled(true);
            }
        }
    }

    /** 未同意玩家：禁止拾取物品 */
    @EventHandler
    @SuppressWarnings("deprecation")
    public void onPickup(PlayerPickupItemEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** 未同意玩家：禁止丢弃物品（防止丢弃公告纸等） */
    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§c请先同意服务器公告！");
        }
    }

    /** 未同意玩家：禁止主副手换物品（防止 F 键把光标上的公告纸移出 GUI） */
    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** 未同意玩家：禁止破坏方块 */
    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** 未同意玩家：禁止放置方块 */
    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** 未同意玩家：禁止使用物品 */
    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        if (pending(event.getPlayer())) {
            event.setCancelled(true);
        }
    }
}
