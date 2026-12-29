package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity.Act;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** What a {@link BrushbuddyEntity} wants, from the most pressing to the idlest. */
final class BrushbuddyGoals {
    private BrushbuddyGoals() {}

    /** Holds it still while an act plays out. */
    static final class Busy extends Goal {
        private final BrushbuddyEntity q;

        Busy(BrushbuddyEntity q) {
            this.q = q;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return q.busy() && !q.seeking;
        }

        @Override
        public void start() {
            q.getNavigation().stop();
        }
    }

    /** After a fright, a short run away from it. */
    static final class Bolt extends Goal {
        private final BrushbuddyEntity q;

        Bolt(BrushbuddyEntity q) {
            this.q = q;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return q.fright != null && !q.busy();
        }

        @Override
        public void start() {
            Vec3 to = DefaultRandomPos.getPosAway(q, 9, 4, q.fright);
            q.fright = null;
            if (to != null) q.getNavigation().moveTo(to.x, to.y, to.z, 1.7);
        }

        @Override
        public boolean canContinueToUse() {
            return !q.getNavigation().isDone();
        }
    }

    /** Lies down beside its witch while she sleeps, or once she has been drawing a good while. */
    static final class DozeByOwner extends Goal {
        /** Ticks it watches her draw before its eyes fall shut. */
        private static final int PATIENCE = 600;
        private final BrushbuddyEntity q;
        private LivingEntity owner;
        private int drawn, asleepFor;

        DozeByOwner(BrushbuddyEntity q) {
            this.q = q;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
        }

        private boolean reason() {
            return owner != null && owner.isAlive() && owner.level() == q.level() && q.distanceToSqr(owner) < 144
                    && (owner.isSleeping() || drawn > PATIENCE && InkScent.drawing(q.level(), owner.getUUID(), 400));
        }

        @Override
        public boolean canUse() {
            if (!q.isTame()) return false;
            owner = q.getOwner();
            if (owner == null) return false;
            // asked every other tick
            drawn = InkScent.drawing(q.level(), owner.getUUID(), 100) ? drawn + 2 : Math.max(0, drawn - 1);
            return reason();
        }

        @Override
        public boolean canContinueToUse() {
            return reason();
        }

        @Override
        public void start() {
            asleepFor = 0;
        }

        @Override
        public void tick() {
            if (q.dozing()) {
                asleepFor++;
                return;
            }
            if (q.distanceToSqr(owner) > 4.5) {
                if (q.tickCount % 10 == 0) q.getNavigation().moveTo(owner, 1);
                if (!q.getNavigation().isDone()) return;
            }
            q.getNavigation().stop();
            if (q.onGround() && !q.busy()) q.act(Act.SLEEP);
        }

        @Override
        public void stop() {
            drawn = 0;
            q.rouse();
        }
    }

    /** In the labyrinth it smells the great glyph on its pillar: now and then it stops, turns its nose that way and sniffs. */
    static final class PointToSpell extends Goal {
        private final BrushbuddyEntity q;
        private Vec3 spell;
        private int t;

        PointToSpell(BrushbuddyEntity q) {
            this.q = q;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!q.isTame() || q.busy() || !q.onGround() || q.getRandom().nextInt(260) != 0) return false;
            LivingEntity owner = q.getOwner();
            if (owner == null || owner.level() != q.level() || q.distanceToSqr(owner) > 100) return false;
            spell = com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives.spellAt((net.minecraft.server.level.ServerLevel) q.level(), q.position());
            return spell != null;
        }

        @Override
        public boolean canContinueToUse() {
            return t < 60;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            t = 0;
            q.getNavigation().stop();
        }

        @Override
        public void tick() {
            float want = (float) (net.minecraft.util.Mth.atan2(spell.z - q.getZ(), spell.x - q.getX()) * net.minecraft.util.Mth.RAD_TO_DEG) - 90;
            float yaw = net.minecraft.util.Mth.approachDegrees(q.getYRot(), want, 11);
            q.setYRot(yaw);
            q.setYBodyRot(yaw);
            q.setYHeadRot(yaw);
            // the sniff takes over from here, so the nose has to be round first
            if (++t >= 12 && Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - want)) < 1) {
                t = 60;
                q.act(Act.SNIFF);
                q.sound(ModSounds.BRUSHBUDDY_SNIFF.get(), 0.5f);
            }
        }
    }

    /** A wild one naps now and then by day, and most of the night. */
    static final class Nap extends Goal {
        private final BrushbuddyEntity q;
        private int left;

        Nap(BrushbuddyEntity q) {
            this.q = q;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return q.onGround() && !q.isTame() && !q.busy() && q.getRandom().nextInt(q.level().isNight() ? 200 : 1200) == 0
                    && q.level().getNearestPlayer(q, 4) == null;
        }

        @Override
        public void start() {
            left = 600 + q.getRandom().nextInt(1200);
            q.getNavigation().stop();
            q.act(Act.SLEEP);
        }

        @Override
        public boolean canContinueToUse() {
            if (--left <= 0 || !q.dozing()) return false;
            Player p = q.level().getNearestPlayer(q, 5);
            // steps wake it, creeping up on it does not
            return p == null || p.isShiftKeyDown() || p.isSpectator() || p.getKnownMovement().horizontalDistanceSqr() < 1e-4 && q.distanceToSqr(p) > 4;
        }

        @Override
        public void stop() {
            q.rouse();
        }
    }

    /** Ink: a pen at work, a line still wet, an open inkwell, or a bottle in someone's hand. */
    static final class SeekInk extends Goal {
        private static final double RANGE = 10;
        private final BrushbuddyEntity q;
        private Vec3 spot;
        private int color, near, giveUp;
        private BlockPos well;
        private Player holder;
        private InkScent.Spot pen;
        private long rest, wellRest, penRest;
        private boolean sniffed;

        SeekInk(BrushbuddyEntity q) {
            this.q = q;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (q.busy() || q.dozing() || (q.tickCount + q.getId()) % 10 > 1) return false;
            long now = q.level().getGameTime();
            forgetAll();
            pen = now < penRest ? null : InkScent.near(q.level(), q.position(), RANGE, 40);
            if (pen != null) {
                spot = pen.at();
                color = pen.color();
                return true;
            }
            if (now < rest) return false;
            for (Player p : q.level().players()) {
                if (p.isSpectator() || p.distanceToSqr(q) > 64) continue;
                ItemStack ink = q.isFood(p.getMainHandItem()) ? p.getMainHandItem() : p.getOffhandItem();
                if (!q.isFood(ink)) continue;
                holder = p;
                spot = p.position();
                return true;
            }
            if (now >= wellRest) {
                wellRest = now + 160 + q.getRandom().nextInt(120);
                well = BlockPos.findClosestMatch(q.blockPosition(), 7, 2, this::full).orElse(null);
                if (well != null) {
                    BlockState s = q.level().getBlockState(well);
                    spot = Vec3.atBottomCenterOf(well);
                    color = BrushbuddyEntity.tailColor(s.getValue(InkwellBlock.INK));
                    return true;
                }
            }
            return false;
        }

        private boolean full(BlockPos p) {
            BlockState s = q.level().getBlockState(p);
            return s.getBlock() instanceof InkwellBlock && s.getValue(InkwellBlock.FILL) > 0;
        }

        private void forgetAll() {
            pen = null;
            holder = null;
            well = null;
            spot = null;
        }

        @Override
        public void start() {
            near = 0;
            giveUp = 0;
            sniffed = false;
            q.seeking = true;
            q.sound(ModSounds.BRUSHBUDDY_SQUEAK.get(), 0.35f);
        }

        @Override
        public boolean canContinueToUse() {
            if (spot == null || q.fright != null || q.dozing() || giveUp > 240 || q.distanceToSqr(spot) > 256) return false;
            if (well != null) return full(well);
            if (holder != null) return holder.isAlive() && holder.level() == q.level() && near < 200
                    && (q.isFood(holder.getMainHandItem()) || q.isFood(holder.getOffhandItem()));
            return true;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            // done, but whether to go on is only asked every other tick, and this runs on every one
            if (spot == null) return;
            if (pen != null) {
                InkScent.Spot now = InkScent.near(q.level(), q.position(), RANGE + 4, InkScent.FRESH);
                if (now != null) { pen = now; spot = now.at(); color = now.color(); }
            } else if (holder != null) spot = holder.position();
            Vec3 look = holder != null ? holder.getEyePosition().subtract(0, 0.5, 0) : well != null ? spot.add(0, 0.5, 0) : spot;
            q.getLookControl().setLookAt(look.x, look.y, look.z, 20, 40);
            if (q.busy()) {
                q.getNavigation().stop();
                return;
            }
            // it stops short of the pen, beside the line and never on it; a wall or ceiling it watches from below
            double keep = well != null ? 0.95 : pen != null ? 1.5 : 2.1;
            double dx = q.getX() - spot.x, dz = q.getZ() - spot.z;
            double flat = Math.sqrt(dx * dx + dz * dz);
            if (flat > keep + 0.35 && (near == 0 || flat > keep + 1.2)) {
                near = 0;
                giveUp++;
                if (q.act() == Act.WATCH) q.act(Act.NONE);
                double k = flat < 1e-3 ? 0 : keep / flat, speed = holder != null && !q.isTame() ? 0.8 : 1.25;
                double tx = spot.x + dx * k, tz = spot.z + dz * k, ty = holder != null || well != null ? spot.y : Math.min(spot.y, q.getY() + 1);
                // a path is content a block short of its end: asked for the very block, and the last steps walked straight
                if (flat < keep + 1.6 && q.getNavigation().isDone()) q.getMoveControl().setWantedPosition(tx, q.getY(), tz, speed);
                else if (q.tickCount % 8 == 0 || q.getNavigation().isDone())
                    q.getNavigation().moveTo(q.getNavigation().createPath(BlockPos.containing(tx, ty + 0.1, tz), 0), speed);
                return;
            }
            q.getNavigation().stop();
            near++;
            if (!sniffed) {
                sniffed = true;
                q.act(Act.SNIFF);
                q.sound(ModSounds.BRUSHBUDDY_SNIFF.get(), 0.5f);
                return;
            }
            if (well != null) {
                dip(1200 + q.getRandom().nextInt(2400));
                return;
            }
            q.act(Act.WATCH);
            // the pen has been up a while: a touch of the wet line for its tail, and it is content
            if (pen != null && q.level().getGameTime() - pen.time() > 50) dip(300);
        }

        private void dip(int restTicks) {
            q.dipIn(color);
            rest = q.level().getGameTime() + restTicks;
            wellRest = rest;
            spot = null;
        }

        @Override
        public void stop() {
            q.seeking = false;
            // it could not get there: it lets be for a while
            if (giveUp > 240) penRest = wellRest = q.level().getGameTime() + 400;
            if (q.act() == Act.WATCH) q.act(Act.NONE);
            if (holder != null) rest = q.level().getGameTime() + 200;
            forgetAll();
            q.getNavigation().stop();
        }
    }
}
