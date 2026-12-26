package com.snakepvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

public class SwordPvp {
    // ---- settings (yahan se badal sakte ho) ----
    static final float LOW_HP = 3.0f;
    static final float FLEE_HP = 6.0f;          // 3 heart pe bhaago (sirf jab khana ho)
    static final double FLEE_FAR_DIST = 20.0;
    static final float HEAL_DONE_HP = 14.0f;
    static final double REACH = 2.95;
    static final double KEEP_DIST = 2.2;
    static final double OUT_DIST = 2.75;
    static final double SPRINT_DIST = 3.2;
    static final double CLOSE_DIST = 0.9;
    static final double FLEE_SAFE_DIST = 8.0;
    static final float CRIT_ENEMY_HP = 8.0f;
    static final double CRIT_CLOSE_DIST = 1.8;
    static final int BLOCKHIT_CHANCE = 2;
    static final int WEB_INTERVAL = 100;        // 100 tick = 5 second
    static final double WEB_PLACE_RANGE = 4.5;
    static final int WEB_HOLD_TICKS = 2;        // cobweb haath me pakad ke itne tick ruko
    static final int WEB_GAP_TICKS = 3;         // 2 cobweb ke beech ke tick

    private final Random rng = new Random();
    private int strafeDir = 1, strafeTimer = 0, webTimer = 0;
    private int wtap = 0, blockTimer = 0;
    private int webStep = 0, webWait = 0;
    private BlockPos webA = null, webB = null;
    private boolean healMode = false;

    boolean matches(Minecraft mc) {
        return KitManager.findBest(mc.player, KitManager::isSword, KitManager::swordScore) >= 0;
    }

    void onActivate(Minecraft mc) {
        healMode = false;
        wtap = 0;
        blockTimer = 0;
        strafeTimer = 0;
        resetWeb();
        webTimer = WEB_INTERVAL;
    }

    void onDeactivate(Minecraft mc) {
        healMode = false;
        resetWeb();
        KitManager.releaseAll(mc);
    }

    private void resetWeb() {
        webStep = 0;
        webWait = 0;
        webA = null;
        webB = null;
    }

    void tick(Minecraft mc, Player target) {
        LocalPlayer me = mc.player;
        if (target == null) {
            KitManager.releaseAll(mc);
            resetWeb();
            return;
        }
        webTimer++;

        int foodIdx = KitManager.findBest(me, s -> KitManager.isFood(me, s), KitManager::foodScore);
        float hp = me.getHealth();
        if (!healMode && hp <= LOW_HP && foodIdx >= 0) healMode = true;
        if (healMode && (hp >= HEAL_DONE_HP || foodIdx < 0)) {
            healMode = false;
            mc.options.keyUse.setDown(false);
        }

        if (healMode) {
            blockTimer = 0;
            resetWeb();
            heal(mc, me, target, foodIdx);
        } else if (hp <= FLEE_HP && foodIdx >= 0) {
            blockTimer = 0;
            resetWeb();
            runAway(mc, me, target);
        } else {
            fight(mc, me, target);
        }
    }

    // ------------------------------------------------------------ FIGHT (hit range me rehna)
    private void fight(Minecraft mc, LocalPlayer me, Player target) {
        mc.options.keyUse.setDown(false);

        if (processWebs(mc, me, target)) return;

        int axeIdx = KitManager.findBest(me, KitManager::isAxe, KitManager::zeroScore);
        boolean axeMode = target.isBlocking() && axeIdx >= 0;
        if (axeMode) {
            if (!KitManager.isAxe(me.getMainHandItem())) KitManager.equip(mc, axeIdx);
        } else if (!KitManager.isSword(me.getMainHandItem())) {
            int swordIdx = KitManager.findBest(me, KitManager::isSword, KitManager::swordScore);
            if (swordIdx >= 0) KitManager.equip(mc, swordIdx);
        }

        KitManager.aimAt(me, target.getBoundingBox().getCenter());

        double dist = KitManager.boxDist(me.getEyePosition(), target.getBoundingBox());
        boolean inWeb = KitManager.inWeb(mc.level, me);

        boolean critMode = !axeMode && (target.getHealth() <= CRIT_ENEMY_HP || dist < CRIT_CLOSE_DIST);

        if (--strafeTimer <= 0) {
            strafeDir = rng.nextBoolean() ? 1 : -1;
            strafeTimer = 8 + rng.nextInt(15);
        }

        boolean outOfRange = dist > OUT_DIST;
        boolean back = dist < CLOSE_DIST;
        boolean fwd = !back && dist > KEEP_DIST;
        if (outOfRange) fwd = true;

        if (wtap > 0) {
            wtap--;
            if (dist < 2.3) fwd = false;
        }

        boolean sprint = fwd && (dist > SPRINT_DIST || (!critMode && outOfRange));
        int strafe = outOfRange ? 0 : strafeDir;

        boolean jump = critMode && me.onGround() && !inWeb && dist <= REACH + 0.2
                && me.getAttackStrengthScale(8f) >= 0.95f;
        move(mc, me, fwd, back, strafe, sprint, jump);

        boolean charged = axeMode || me.getAttackStrengthScale(0.5f) >= 0.95f;
        if (dist <= REACH && charged) {
            boolean attack = true;
            if (critMode && !inWeb) {
                attack = me.fallDistance > 0 && !me.onGround() && !me.onClimbable()
                        && !me.isInWater() && !me.isSprinting();
            }
            if (attack) {
                mc.gameMode.attack(me, target);
                me.swing(InteractionHand.MAIN_HAND);
                if (!critMode && !axeMode) wtap = 2;
                if (!axeMode && me.getOffhandItem().is(Items.SHIELD) && rng.nextInt(BLOCKHIT_CHANCE) == 0) {
                    blockTimer = 2;
                }
            }
        }

        if (blockTimer > 0) {
            blockTimer--;
            if (KitManager.isSword(me.getMainHandItem()) && me.getOffhandItem().is(Items.SHIELD)) {
                mc.options.keyUse.setDown(true);
            }
        }
    }
        // ------------------------------------------------------------ RUN AWAY (3 heart pe, khana ho tab)
    private void runAway(Minecraft mc, LocalPlayer me, Player target) {
        mc.options.keyUse.setDown(false);
        double dist = Math.sqrt(me.distanceToSqr(target));
        if (dist >= FLEE_FAR_DIST) {
            KitManager.stopMovement(mc);
            return;
        }
        flee(mc, me, target);
    }

    // ------------------------------------------------------------ HEAL
    private void heal(Minecraft mc, LocalPlayer me, Player target, int foodIdx) {
        double dist = Math.sqrt(me.distanceToSqr(target));
        if (dist < FLEE_SAFE_DIST) {
            mc.options.keyUse.setDown(false);
            flee(mc, me, target);
            return;
        }
        KitManager.stopMovement(mc);
        KitManager.aimAt(me, target.getBoundingBox().getCenter());
        boolean eating = me.isUsingItem() && KitManager.hasFoodComponent(me.getMainHandItem());
        if (!eating) KitManager.equip(mc, foodIdx);
        mc.options.keyUse.setDown(true);
    }

    private void flee(Minecraft mc, LocalPlayer me, Player target) {
        double ax = me.getX() - target.getX();
        double az = me.getZ() - target.getZ();
        if (ax * ax + az * az < 1e-4) ax = 1;
        float yaw = (float) (Math.toDegrees(Math.atan2(az, ax)) - 90.0);
        KitManager.setRotation(me, yaw, 0f);
        move(mc, me, true, false, 0, true, rng.nextInt(12) == 0);
    }

    // ------------------------------------------------------------ MOVE (cobweb se bachte huve)
    private void move(Minecraft mc, LocalPlayer me, boolean fwd, boolean back, int strafe,
                      boolean sprint, boolean jump) {
        double yawR = Math.toRadians(me.getYRot());
        double fx = -Math.sin(yawR), fz = Math.cos(yawR);
        double rx = -Math.cos(yawR), rz = -Math.sin(yawR);
        Level lvl = mc.level;

        if (fwd && KitManager.webAhead(lvl, me, fx, fz)) {
            fwd = false;
            if (strafe == 0) strafe = rng.nextBoolean() ? 1 : -1;
        }
        if (back && KitManager.webAhead(lvl, me, -fx, -fz)) back = false;
        if (strafe > 0 && KitManager.webAhead(lvl, me, rx, rz)) {
            strafe = KitManager.webAhead(lvl, me, -rx, -rz) ? 0 : -1;
            strafeDir = -1;
        } else if (strafe < 0 && KitManager.webAhead(lvl, me, -rx, -rz)) {
            strafe = KitManager.webAhead(lvl, me, rx, rz) ? 0 : 1;
            strafeDir = 1;
        }
        if (KitManager.inWeb(lvl, me)) {
            back = false;
            strafe = 0;
            jump = false;
        }

        mc.options.keyUp.setDown(fwd);
        mc.options.keyDown.setDown(back);
        mc.options.keyLeft.setDown(strafe < 0);
        mc.options.keyRight.setDown(strafe > 0);
        mc.options.keySprint.setDown(sprint && fwd);
        mc.options.keyJump.setDown(jump && me.onGround());
        if (!(sprint && fwd)) me.setSprinting(false);
    }

    // ------------------------------------------------------------ COBWEB (2 web, zameen par, ek doosre ke bagal me)
    /** true = is tick me cobweb ka kaam chal raha hai (fight skip). */
    private boolean processWebs(Minecraft mc, LocalPlayer me, Player target) {
        int webIdx = KitManager.findBest(me, KitManager::isWeb, KitManager::zeroScore);
        Level lvl = mc.level;

        // naya round shuru karna
        if (webStep == 0) {
            if (webTimer < WEB_INTERVAL || webIdx < 0) return false;
            if (me.distanceTo(target) > WEB_PLACE_RANGE) return false;
            BlockPos feet = target.blockPosition();
            if (KitManager.isWebBlock(lvl, feet) || KitManager.isWebBlock(lvl, feet.above())) return false;

            webA = pickFirst(lvl, me, target);
            if (webA == null) return false;
            webB = pickSecond(lvl, me, target, webA);
            webStep = 1;
            webWait = 0;
        }

        if (webIdx < 0) {
            resetWeb();
            return false;
        }

        KitManager.stopMovement(mc);
        mc.options.keyUse.setDown(false);
        webWait++;

        switch (webStep) {
            case 1 -> { // cobweb haath me pakdo
                KitManager.equip(mc, webIdx);
                if (KitManager.isWeb(me.getMainHandItem()) && webWait > WEB_HOLD_TICKS) {
                    webStep = 2;
                    webWait = 0;
                } else if (webWait > 20) {
                    finishWeb();
                    return false;
                }
            }
            case 2 -> { // pehle cobweb ki jagah (zameen) par aim
                aimGround(me, webA);
                webStep = 3;
            }
            case 3 -> { // pehla cobweb lagao
                aimGround(me, webA);
                placeAt(mc, me, webA);
                webStep = 4;
                webWait = 0;
            }
            case 4 -> { // gap
                if (webWait >= WEB_GAP_TICKS) {
                    if (webB == null) {
                        finishWeb();
                        return false;
                    }
                    webStep = 5;
                }
            }
            case 5 -> { // doosre cobweb ki jagah par aim
                aimGround(me, webB);
                webStep = 6;
            }
            case 6 -> { // doosra cobweb lagao
                aimGround(me, webB);
                placeAt(mc, me, webB);
                webStep = 7;
                webWait = 0;
            }
            case 7 -> { // gap, phir khatam
                if (webWait >= WEB_GAP_TICKS) {
                    finishWeb();
                    return false;
                }
            }
            default -> {
                finishWeb();
                return false;
            }
        }
        return true;
    }

    private void finishWeb() {
        resetWeb();
        webTimer = 0;
    }

    private boolean spotOk(Level lvl, LocalPlayer me, BlockPos p) {
        BlockState s = lvl.getBlockState(p);
        if (!(s.isAir() || s.canBeReplaced()) || !s.getFluidState().isEmpty()) return false;
        BlockPos below = p.below();
        if (!lvl.getBlockState(below).isFaceSturdy(lvl, below, Direction.UP)) return false;
        if (p.equals(me.blockPosition())) return false;
        return me.getEyePosition().distanceTo(Vec3.atCenterOf(p)) <= WEB_PLACE_RANGE;
    }

    /** pehla cobweb: enemy ke pair wala block (zameen par). */
    private BlockPos pickFirst(Level lvl, LocalPlayer me, Player target) {
        BlockPos feet = target.blockPosition();
        for (int dy = 0; dy >= -2; dy--) {
            BlockPos p = feet.offset(0, dy, 0);
            if (spotOk(lvl, me, p)) return p;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = feet.relative(d);
            if (spotOk(lvl, me, p)) return p;
        }
        return null;
    }

    /** doosra cobweb: pehle ke bagal wala block, enemy ke peeche ki taraf pehle. */
    private BlockPos pickSecond(Level lvl, LocalPlayer me, Player target, BlockPos a) {
        Direction away = Direction.getNearest(
                target.getX() - me.getX(), 0, target.getZ() - me.getZ());
        BlockPos p = a.relative(away);
        if (spotOk(lvl, me, p)) return p;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (d == away) continue;
            p = a.relative(d);
            if (spotOk(lvl, me, p)) return p;
        }
        return null;
    }

    /** zameen ke block (jahan cobweb lagega uske neeche wala) ki upari sataha par aim. */
    private void aimGround(LocalPlayer me, BlockPos pos) {
        KitManager.aimAt(me, Vec3.atCenterOf(pos.below()).add(0, 0.5, 0));
    }

    private void placeAt(Minecraft mc, LocalPlayer me, BlockPos pos) {
        BlockPos support = pos.below();
        Vec3 hit = Vec3.atCenterOf(support).add(0, 0.5, 0);
        mc.gameMode.useItemOn(me, InteractionHand.MAIN_HAND,
                new BlockHitResult(hit, Direction.UP, support, false));
        me.swing(InteractionHand.MAIN_HAND);
    }
}
