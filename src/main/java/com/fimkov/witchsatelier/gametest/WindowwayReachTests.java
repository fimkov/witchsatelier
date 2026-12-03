package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.mixin.ServerGamePacketListenerAccess;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Reaching through a Windowway: the server takes a witch's breaking, placing and striking on a window's far side, sent
 * with the game's own packets as her client sends them, when the whole way there (to the near disc and on from the far
 * one) is within her reach, though the thing itself lies past her reach in the world. Once the windows close the same
 * requests are too far again.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class WindowwayReachTests {
    /** A window on the west wall, looking east into the room, its plane at x 2. */
    private static final BlockPos WEST = new BlockPos(1, 2, 5);
    /** A door on the east wall, looking west into the room, its plane at x 10. */
    private static final BlockPos DOOR = new BlockPos(10, 1, 5);
    /**
     * Where she stands: just in front of the west window, looking into it, more than six blocks from the door across
     * the room (a mock player has a creative witch's reach: five blocks, and the server's one more).
     */
    private static final Vec3 STAND = new Vec3(2.3, 1, 5.5);
    /** A block just inside the door, the floor block before it, and a pig beside them: all a step through the door. */
    private static final BlockPos TARGET = new BlockPos(9, 2, 5), FLOOR = new BlockPos(9, 0, 5), PIG = new BlockPos(9, 1, 3);

    private static void room(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        for (int y = 1; y <= 4; y++) {
            for (int k = 2; k <= 8; k++) {
                h.setBlock(1, y, k, Blocks.STONE);
                h.setBlock(10, y, k, Blocks.STONE);
            }
            for (int k = 2; k <= 9; k++) {
                h.setBlock(k, y, 1, Blocks.STONE);
                h.setBlock(k, y, 9, Blocks.STONE);
            }
        }
    }

    private static SurfacePlane plane(GameTestHelper h, BlockPos block, Direction face) {
        return SurfacePlane.of(h.absolutePos(block), face);
    }

    private static Vec3 center(BlockPos block, Vec3 toFace) {
        return Vec3.atCenterOf(block).add(toFace);
    }

    /** A plain window, which pairs with its witch's next plain one. */
    private static List<InkStroke> bare(GameTestHelper h, BlockPos block, Direction face, Vec3 toFace, ServerPlayer who) {
        SurfacePlane p = plane(h, block, face);
        return GlyphService.inscribe(h.getLevel(), p, new GlyphSketch(p.toUV(h.absoluteVec(center(block, toFace))), 2.0)
                .ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, who);
    }

    private static PortalFrame frame(GameTestHelper h, BlockPos block, Direction face, Vec3 toFace) {
        SurfacePlane p = plane(h, block, face);
        Vec3 c = h.absoluteVec(center(block, toFace));
        ActiveSpell sp = GlyphService.activeSpells(h.getLevel()).stream()
                .filter(x -> p.equals(x.plane) && x.program.origin().distanceTo(c) < 1.5).findFirst().orElse(null);
        PortalFrame f = sp == null ? null : WindowwayService.frameOf(sp);
        if (f == null) h.fail("no open window at " + block + " facing " + face);
        return f;
    }

    /** Whether the game, without any window, would call a block in reach of her. */
    private static boolean plainReach(ServerPlayer p, BlockPos pos) {
        double r = p.blockInteractionRange() + 1.0;
        return new AABB(pos).distanceToSqr(p.getEyePosition()) < r * r;
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 100, batch = "ww_reach")
    public static void sheBreaksPlacesAndStrikesThroughAWindow(GameTestHelper h) {
        room(h);
        ServerPlayer witch = h.makeMockServerPlayerInLevel();
        List<InkStroke> ink = new ArrayList<>();
        ink.addAll(bare(h, WEST, Direction.EAST, new Vec3(0.5, 0, 0), witch));
        ink.addAll(bare(h, DOOR, Direction.WEST, new Vec3(-0.5, 0.5, 0), witch));
        h.setBlock(TARGET, Blocks.STONE);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, PIG);
        BlockPos target = h.absolutePos(TARGET), floor = h.absolutePos(FLOOR), placed = floor.above();
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame west = frame(h, WEST, Direction.EAST, new Vec3(0.5, 0, 0));
                    PortalFrame door = frame(h, DOOR, Direction.WEST, new Vec3(-0.5, 0.5, 0));
                    if (west.link() != door.id()) h.fail("the window and the door should pair");
                    Vec3 at = h.absoluteVec(STAND);
                    witch.moveTo(at.x, at.y, at.z, 90, 0);
                    ((ServerGamePacketListenerAccess) witch.connection).witchsatelier$setAwaitingPositionFromClient(null);
                    witch.setGameMode(GameType.CREATIVE);
                    if (plainReach(witch, target) || plainReach(witch, floor))
                        h.fail("the test is no test: the door's side of the room should be out of her plain reach; her eye is at "
                                + witch.getEyePosition() + " (" + h.relativeVec(witch.getEyePosition()) + "), reach " + witch.blockInteractionRange()
                                + ", " + Math.sqrt(new AABB(target).distanceToSqr(witch.getEyePosition())) + " to the block");
                    double entityRoom = witch.entityInteractionRange() + 1.0;
                    if (pig.getBoundingBox().distanceToSqr(witch.getEyePosition()) < entityRoom * entityRoom)
                        h.fail("the test is no test: the pig should be out of her plain reach");

                    if (!witch.canInteractWithBlock(target, 1.0)) h.fail("a block just inside the door should be in her reach through the window");
                    witch.gameMode.handleBlockBreakAction(target, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.EAST,
                            h.getLevel().getMaxBuildHeight(), 1);
                    if (!h.getLevel().getBlockState(target).isAir()) h.fail("she should break the block through the window");

                    witch.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE));
                    BlockHitResult top = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
                    witch.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, top, 2));
                    if (!h.getLevel().getBlockState(placed).is(Blocks.COBBLESTONE)) h.fail("she should place a block on the floor through the window");

                    float before = pig.getHealth();
                    witch.connection.handleInteract(ServerboundInteractPacket.createAttackPacket(pig, false));
                    if (!(pig.getHealth() < before)) h.fail("she should strike the pig through the window");

                    GlyphService.eraseStrokes(h.getLevel(), ink.stream().map(InkStroke::id).toList());
                })
                .thenExecuteAfter(3, () -> {
                    // the windows are gone: the same blocks are out of reach again
                    if (WindowwayService.frames(h.getLevel()).stream().anyMatch(f -> f.center().distanceTo(witch.position()) < 12))
                        h.fail("the windows should have closed");
                    if (witch.canInteractWithBlock(placed, 1.0)) h.fail("with the windows shut the door's side should be out of reach");
                    witch.gameMode.handleBlockBreakAction(placed, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.EAST,
                            h.getLevel().getMaxBuildHeight(), 3);
                    if (h.getLevel().getBlockState(placed).isAir()) h.fail("with the windows shut she should not break a block across the room");
                    pig.discard();
                    h.getLevel().getServer().getPlayerList().remove(witch);
                })
                .thenSucceed();
    }
}
