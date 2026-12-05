package bbc.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/** 인벤토리에서 재료 세기 · 빼기 */
public final class Inv {
    private Inv() {}

    public static int count(ServerPlayerEntity p, Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().size(); i++) { ItemStack s = p.getInventory().getStack(i); if (s.isOf(item)) n += s.getCount(); }
        return n;
    }

    /** n 개가 있으면 빼고 true (크리에이티브는 빼지 않음) */
    public static boolean take(ServerPlayerEntity p, Item item, int n) {
        if (n <= 0 || p.isCreative()) return true;
        if (count(p, item) < n) return false;
        int left = n;
        for (int i = 0; i < p.getInventory().size() && left > 0; i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (!s.isOf(item)) continue;
            int k = Math.min(left, s.getCount());
            s.decrement(k); left -= k;
        }
        return true;
    }

    /** 주고, 넘치면 발밑에 떨어뜨림 */
    public static void give(ServerPlayerEntity p, ItemStack s) {
        if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
    }
}
