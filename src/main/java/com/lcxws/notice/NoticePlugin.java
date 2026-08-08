package com.lcxws.notice;

import com.lcxws.notice.command.NoticeCommand;
import com.lcxws.notice.gui.GUIHandler;
import com.lcxws.notice.listener.PlayerListener;
import com.lcxws.notice.manager.NoticeManager;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 公告同意插件主类
 * 核心功能：玩家入服强制阅读公告并完成"放纸 + 点羊毛"验证，管理员可动态更新公告并强制在线玩家重新确认。
 */
public final class NoticePlugin extends JavaPlugin {

    private static NoticePlugin instance;

    private NoticeManager noticeManager;
    private GUIHandler guiHandler;

    @Override
    public void onEnable() {
        instance = this;
        noticeManager = new NoticeManager(this);
        guiHandler = new GUIHandler(this);

        // 注册事件监听
        Bukkit.getPluginManager().registerEvents(new PlayerListener(this), this);

        // 注册 /notice 命令
        NoticeCommand command = new NoticeCommand(this);
        if (getCommand("notice") != null) {
            getCommand("notice").setExecutor(command);
            getCommand("notice").setTabCompleter(command);
        }

        getLogger().info("公告同意插件已启用，当前公告版本: " + noticeManager.getVersion());
    }

    @Override
    public void onDisable() {
        // 清理所有 GUI 会话与重开任务
        for (Player p : Bukkit.getOnlinePlayers()) {
            guiHandler.destroy(p.getUniqueId());
        }
        instance = null;
        getLogger().info("公告同意插件已禁用");
    }

    /**
     * 强制所有在线玩家重新确认公告（"糊脸"）
     *
     * @param bumpVersion true = 公告内容已变化，递增版本号（/notice set 使用）；false = 内容未变仅要求再次确认（/notice all 使用）
     */
    public void forceRefreshAll(boolean bumpVersion) {
        if (bumpVersion) {
            noticeManager.bumpVersion();
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            // 清除已同意状态 -> 加入未同意集合
            noticeManager.invalidate(p.getUniqueId());
            // 若正在公告 GUI 中，先安静关闭（取消重开任务、清除会话）
            guiHandler.closeQuietly(p);
            // 全局明显提示 + 音效
            p.sendTitle("§c§l公告已更新，请重新确认！", "§e请仔细阅读公告并点击同意羊毛", 10, 60, 10);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);
            // 立即重新弹出公告 GUI
            guiHandler.openGui(p);
        }
    }

    public static NoticePlugin getInstance() {
        return instance;
    }

    public NoticeManager getNoticeManager() {
        return noticeManager;
    }

    public GUIHandler getGuiHandler() {
        return guiHandler;
    }
}
