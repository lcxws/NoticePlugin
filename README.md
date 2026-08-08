# NoticePlugin 公告同意插件

玩家进入服务器时强制弹出 9×3 公告确认界面：必须按照随机指示把"公告纸"移动到指定位置并点击"同意"羊毛才能正常游戏；管理员可实时更新公告并强制所有在线玩家重新确认。

兼容 **Paper / Spigot / Mohist 1.20.x**（仅使用 Bukkit + Adventure API，无第三方依赖）。

## 功能

- 入服强制弹出 27 格公告 GUI，随机目标格（第 2~9 格）防机械化操作
- 公告纸通过 PersistentDataContainer（随机 nonce + 目标槽位）双重校验，防伪造防作弊
- 验证通过前：冻结移动、禁聊天、禁交互、禁伤害、禁命令（`/notice` 例外）
- 按 Esc 关闭界面会立即强制重开，无法绕过
- 公告纸永远无法被带出 GUI（背包点击、Shift、数字键、双击、丢弃、F 换手、关闭界面归还等路径全部封死）
- 全局公告版本号：内容变化后在线玩家必须重新确认
- `/notice set` 实时更新公告并"糊脸"所有在线玩家（Title + 音效 + 重开 GUI）

## 安装

1. 从 [Releases](https://github.com/lcxws/NoticePlugin/releases) 下载 `NoticePlugin-x.x.x.jar`
2. 放入服务器 `plugins` 文件夹，重启（或 `/reload`）
3. 控制台出现 `公告同意插件已启用` 即成功

## 命令

| 命令 | 权限 | 说明 |
|------|------|------|
| `/notice` | 所有人 | 查看当前公告内容 |
| `/notice set <内容>` | `notice.admin` | 更新公告（支持 `&` 颜色、`\n` 换行），版本号 +1，强制所有在线玩家重新确认 |
| `/notice all` | `notice.admin` | 公告不变，单纯强制所有在线玩家再次确认 |
| `/notice reload` | `notice.admin` | 重载（公告为动态内容，不持久化） |

例：`/notice set &6欢迎来到 &b服务器&r\n&7请遵守规则`（聊天栏输入 `\n` 即换行）

### 权限

| 权限 | 默认 | 说明 |
|------|------|------|
| `notice.admin` | op | 设置公告、强制重新确认 |

## 玩家流程

1. 进服自动弹出公告确认界面
2. 阅读公告纸名称（含随机提示"请将这张纸放在第一行的第 X 格"）
3. 把纸移动到指定格子，点击**绿色羊毛** = 同意进入
4. 点击**红色羊毛** = 拒绝并退出服务器

## 构建

```bash
./gradlew build
# 产物: build/libs/NoticePlugin-1.0.0.jar
```

要求：JDK 17+

## 技术说明

- 公告内容、随机目标格全部动态生成，不写入配置文件（内存态，重启后玩家需重新确认）
- 跨端兼容：点击判定使用 `InventoryAction`（Paper 与 Mohist 分叉的 Click/ClickType 枚举命名不一致，InventoryAction 两端一致）
- 点击决策为核心纯逻辑类 `ClickLogic`，附 34 条表驱动回归测试

## 许可证

[MIT](LICENSE)
