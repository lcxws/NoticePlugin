package com.lcxws.notice.command;

import com.lcxws.notice.NoticePlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Arrays;
import java.util.List;

/**
 * /notice 命令
 * <p>
 * /notice              - 查看当前公告内容（聊天栏输出）
 * /notice set <内容>   - 设置新公告（递增版本号并强制所有在线玩家重新确认），需 notice.admin
 * /notice all          - 强制所有在线玩家重新确认当前公告，需 notice.admin
 * /notice reload       - 重载（公告为动态内容不持久化），需 notice.admin
 */
public class NoticeCommand implements CommandExecutor, TabCompleter {

    private final NoticePlugin plugin;

    public NoticeCommand(NoticePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            // 查看当前公告
            sender.sendMessage("§6========== §e当前服务器公告 §6==========");
            sender.sendMessage("§7公告版本: §b" + plugin.getNoticeManager().getVersion());
            for (String line : plugin.getNoticeManager().getContent().split("\n")) {
                sender.sendMessage(line);
            }
            sender.sendMessage("§6====================================");
            sender.sendMessage("§7用法: /notice set <内容> | all | reload");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "set": {
                if (!requireAdmin(sender)) {
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("§c用法: /notice set <公告内容>");
                    return true;
                }
                // 合并参数为完整公告；支持 \n 换行与 & 颜色代码
                String newContent = String.join(" ", Arrays.copyOfRange(args, 1, args.length))
                        .replace("\\n", "\n");
                newContent = ChatColor.translateAlternateColorCodes('&', newContent);
                plugin.getNoticeManager().setContent(newContent);
                // 递增版本号并"糊脸"所有在线玩家
                plugin.forceRefreshAll(true);
                Bukkit.broadcastMessage("§6[公告] §e管理员更新了服务器公告（版本 "
                        + plugin.getNoticeManager().getVersion() + "），请所有在线玩家重新确认！");
                sender.sendMessage("§a公告已更新并已强制所有在线玩家重新确认。");
                return true;
            }
            case "all": {
                if (!requireAdmin(sender)) {
                    return true;
                }
                // 内容未变，仅强制再次确认
                plugin.forceRefreshAll(false);
                Bukkit.broadcastMessage("§6[公告] §e管理员要求所有在线玩家重新确认公告！");
                sender.sendMessage("§a已强制所有在线玩家重新确认公告。");
                return true;
            }
            case "reload": {
                if (!requireAdmin(sender)) {
                    return true;
                }
                // 公告为动态内容，不写入配置文件，无需实际重载
                sender.sendMessage("§a公告为动态生成内容（不持久化到配置文件），当前公告版本: §b"
                        + plugin.getNoticeManager().getVersion());
                return true;
            }
            default:
                sender.sendMessage("§c未知子命令！用法: /notice [set <内容>|all|reload]");
                return true;
        }
    }

    private boolean requireAdmin(CommandSender sender) {
        if (sender.hasPermission("notice.admin")) {
            return true;
        }
        sender.sendMessage("§c你没有权限使用此命令！");
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return List.of("set", "all", "reload").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
