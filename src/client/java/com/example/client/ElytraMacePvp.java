package com.snakepvp;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Predicate;

/** Elytra Mace assist: glide karo. Mod aim + chestplate haath me leke right-click + mace haath me leke hit + khud Z (OFF). */
public class ElytraMacePvp {
    // ---- settings (yahan se badal sakte ho) ----
    static final double REACH = 3.0;
    static final double TRIGGER_BASE = 1.2;     // reach se itna pehle chestplate swap shuru
    static final double TRIGGER_SPEED = 0.35;   // speed jitni zyada, utna pehle
    static final double AIM_RANGE = 120.0;
    static final int HIT_TIMEOUT = 40;

    enum State { IDLE, SWAP, HIT }

    private State state = State.IDLE;
    private int t = 0;
    private boolean axeDone = false;

    static boolean isMace(ItemStack s) { return s.is(Items.MACE); }

    static boolean isElytraOk(ItemStack s) {
        return s.is(Items.ELYTRA) && s.getDamageValue() < s.getMaxDamage() - 1;
    }

    static boolean isChestplate(ItemStack s) {
        return !s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().endsWith("_chestplate");
    }

    private static boolean has(Player p, Predicate<ItemStack> f) {
        return KitManager.findBest(p, f, KitManager::zeroScore) >= 0;
    }

    private static boolean wearingChestplate(Player p) {
        return isChestplate(p.getItemBySlot(EquipmentSlot.CHEST));
    }

    boolean matches(Minecraft mc) {
        Player p = mc.player;
        boolean elytra = isElytraOk(p.getItemBySlot(EquipmentSlot.CHEST)) || has(p, ElytraMacePvp::isElytraOk);
        boolean chest = wearingChestplate(p) || has(p, ElytraMacePvp::isChestplate);
        return elytra && chest && has(p, ElytraMacePvp::isMace);
    }

    void onActivate(Minecraft mc) {
        state = State.IDLE;
        t = 0;
        axeDone = false;
    }

    void onDeactivate(Minecraft mc) {
        state = State.IDLE;
    }

    void tick(Minecraft mc, Player target) {
        LocalPlayer me = mc.player;

        if (target == null || me.isInWater()) {
            state = State.IDLE;
            return;
        }

        double dist = KitManager.boxDist(me.getEyePosition(), target.getBoundingBox());

        // ---- IDLE: glide chalu ho to har tick instant aim ----
        if (state == State.IDLE) {
            if (!me.isFallFlying() || Math.sqrt(me.distanceToSqr(target)) > AIM_RANGE) return;
            KitManager.aimAt(me, target.getBoundingBox().getCenter());
            double trigger = REACH + TRIGGER_BASE + me.getDeltaMovement().length() * TRIGGER_SPEED;
            if (dist <= trigger) {
                state = wearingChestplate(me) ? State.HIT : State.SWAP;
                t = 0;
                axeDone = false;
            }
            return;
        }

        KitManager.aimAt(me, target.getBoundingBox().getCenter());

        // ---- SWAP: chestplate haath me, right-click (elytra haath me aa jati hai) ----
        if (state == State.SWAP) {
            int idx = KitManager.findBest(me, ElytraMacePvp::isChestplate, KitManager::zeroScore);
            if (idx < 0) {
                state = State.IDLE;
                return;
            }
            KitManager.equip(mc, idx);
            mc.gameMode.useItem(me, InteractionHand.MAIN_HAND);
            me.swing(InteractionHand.MAIN_HAND);
            state = State.HIT;
            t = 0;
            return;
        }

        // ---- HIT: (shield ho to axe) phir mace haath me, hit, phir khud Z ----
        t++;
        if (t > HIT_TIMEOUT) {
            state = State.IDLE;
            return;
        }

        int axeIdx = KitManager.findBest(me, KitManager::isAxe, KitManager::zeroScore);
        if (target.isBlocking() && axeIdx >= 0 && !axeDone) {
            KitManager.equip(mc, axeIdx);
            if (dist <= REACH) {
                mc.gameMode.attack(me, target);
                me.swing(InteractionHand.MAIN_HAND);
                axeDone = true;
            }
            return;
        }

        int maceIdx = KitManager.findBest(me, ElytraMacePvp::isMace, KitManager::zeroScore);
        if (maceIdx >= 0) KitManager.equip(mc, maceIdx);

        if (dist <= REACH && isMace(me.getMainHandItem())) {
            mc.gameMode.attack(me, target);
            me.swing(InteractionHand.MAIN_HAND);
            state = State.IDLE;
            pressToggleKey(mc); // khud Z: PvP OFF, selected PvP wahi rehta hai
        }
    }

    /** Z (ya jo bhi aapne toggle key rakhi ho) ka dabna simulate karta hai. */
    private void pressToggleKey(Minecraft mc) {
        for (KeyMapping k : mc.options.keyMappings) {
            if (k.getName().equals("key.snakepvp.toggle")) {
                KeyMapping.click(InputConstants.getKey(k.saveString()));
                return;
            }
        }
    }
}
