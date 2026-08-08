package com.lcxws.notice.manager;

import com.lcxws.notice.NoticePlugin;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 公告状态管理器（全部为内存态，不写配置文件）
 * <p>
 * 维护：公告内容、公告版本号、未同意玩家集合、玩家已通过的公告版本
 */
public class NoticeManager {

    private final NoticePlugin plugin;

    /** 默认公告内容，支持 \n 换行与 § 颜色代码 */
    private String content = "§6§l欢迎来到服务器！\n"
            + "§e请仔细阅读以下公告内容：\n"
            + "§71. 禁止作弊、使用外挂及利用漏洞\n"
            + "§72. 请文明聊天，尊重每一位玩家\n"
            + "§73. 禁止破坏公共财产\n"
            + "§74. 违者将视情节给予处罚\n"
            + "§6确认无异议后，请按纸张提示完成验证";

    /** 公告版本号：内容或随机规则变化时递增 */
    private int version = 1;

    /** 未同意公告的玩家（处于限制状态） */
    private final Set<UUID> pending = new HashSet<>();

    /** 玩家已通过的公告版本（仅内存，服务器重启后重新验证） */
    private final Map<UUID, Integer> agreed = new HashMap<>();

    public NoticeManager(NoticePlugin plugin) {
        this.plugin = plugin;
    }

    public String getContent() {
        return content;
    }

    public int getVersion() {
        return version;
    }

    /** 设置新公告内容（版本号由 forceRefreshAll 统一递增） */
    public void setContent(String newContent) {
        this.content = newContent;
    }

    public void bumpVersion() {
        this.version++;
    }

    public boolean isPending(UUID id) {
        return pending.contains(id);
    }

    /** 玩家是否需要验证：从未同意过，或通过的版本与当前版本不一致 */
    public boolean needsVerification(Player p) {
        Integer v = agreed.get(p.getUniqueId());
        return v == null || v != version;
    }

    public void markPending(UUID id) {
        pending.add(id);
    }

    /** 作废玩家已同意状态并加入未同意集合（用于 /notice set、/notice all） */
    public void invalidate(UUID id) {
        agreed.remove(id);
        pending.add(id);
    }

    /** 验证通过：移出未同意集合，记录通过的公告版本 */
    public void markAgreed(UUID id) {
        pending.remove(id);
        agreed.put(id, version);
    }

    /** 玩家退出时仅从未同意集合移除（已同意版本保留，同版本重进无需再验证） */
    public void removePending(UUID id) {
        pending.remove(id);
    }
}
