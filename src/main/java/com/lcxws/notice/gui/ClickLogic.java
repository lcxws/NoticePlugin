package com.lcxws.notice.gui;

/**
 * 公告 GUI 点击决策（纯逻辑、无 Bukkit 依赖，便于独立验证）
 * <p>
 * 规则：
 * 1. 只有"拿起/放置"类动作（PICKUP 系列、PLACE 系列）可能放行——用 InventoryAction 判断，
 *    而非 Click/ClickType 枚举，因为 Paper 与 Mohist 分叉的点击枚举名不同而 InventoryAction 两端一致，
 *    保证同一份 jar 在 Paper、Spigot、Mohist 上都能正确工作；
 *    其余动作（shift、数字键、双击、F 键换手、丢弃、创造克隆、未知等）一律拒绝；
 * 2. 第一行（slot 0~8）：空手点公告纸 = 拿起；手上是公告纸点空格 = 放下；
 * 3. 点绿色羊毛 = 触发同意校验；点红色羊毛 = 拒绝踢出；
 * 4. 其余情况（背包区域、玻璃板、空位、非公告纸物品、GUI 外）一律拒绝。
 */
enum ClickDecision {
    PICKUP,       // 拿起公告纸（放行）
    PLACE,        // 放下公告纸（放行）
    CHECK_GREEN,  // 点击绿色羊毛：校验目标槽位
    CHECK_RED,    // 点击红色羊毛：踢出
    DENY          // 一律取消
}

final class ClickLogic {

    private ClickLogic() {
    }

    static ClickDecision decide(boolean isPickupOrPlace, int rawSlot,
                                boolean cursorEmpty, boolean cursorIsNoticePaper,
                                boolean currentEmpty, boolean currentIsNoticePaper,
                                boolean currentIsGreenWool, boolean currentIsRedWool) {
        // 非拿起/放置动作（shift/数字键/双击/F换手/丢弃/创造克隆/未知等）或 GUI 外点击：拒绝
        if (!isPickupOrPlace || rawSlot < 0) {
            return ClickDecision.DENY;
        }
        // 第一行 slot 0~8：拿起 / 放下公告纸
        if (rawSlot <= 8) {
            if (cursorEmpty && currentIsNoticePaper) {
                return ClickDecision.PICKUP;
            }
            if (cursorIsNoticePaper && currentEmpty) {
                return ClickDecision.PLACE;
            }
        }
        // 点击羊毛
        if (currentIsGreenWool) {
            return ClickDecision.CHECK_GREEN;
        }
        if (currentIsRedWool) {
            return ClickDecision.CHECK_RED;
        }
        // 其余全部拒绝
        return ClickDecision.DENY;
    }
}
