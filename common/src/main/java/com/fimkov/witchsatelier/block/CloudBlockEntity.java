package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The heart of a cloud: how large it is, which columns it fills and how high, and when it began to swell or to thin
 * away. One of these draws the whole cloud, however wide.
 */
public class CloudBlockEntity extends BlockEntity {
    public static final byte SWELLING = 0, THINNING = 1;

    /** A client's picture of this cloud: its lobes, its dents and its breath. */
    public interface Look {
        void tick(CloudBlockEntity be);
    }

    public static java.util.function.Function<CloudBlockEntity, Look> looks = be -> null;

    private float radius = 1.5f;
    private Vec3 centre = Vec3.ZERO;
    private int half, cornerX, cornerZ, floor;
    private byte[] tops = new byte[1];
    private long seed;
    private byte phase;
    private long since;
    /** Counts what the client was told, so it knows when to shape its lobes anew. */
    private int revision = 1;
    private Look look;

    public CloudBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.CLOUD_BE.get(), pos, state);
    }

    /**
     * @param centre the middle of the cloud on its floor, in the world
     * @param floor  the y of its lowest blocks
     * @param tops   the height of each column in sixteenths, 0 for none, by {@code (dz) * (2 * half + 1) + dx} from the corner
     */
    public void shape(Vec3 centre, float radius, int floor, int cornerX, int cornerZ, int half, byte[] tops, long seed, byte phase, long since) {
        this.centre = centre.subtract(Vec3.atLowerCornerOf(worldPosition));
        this.radius = radius;
        this.floor = floor - worldPosition.getY();
        this.cornerX = cornerX - worldPosition.getX();
        this.cornerZ = cornerZ - worldPosition.getZ();
        this.half = half;
        this.tops = tops.clone();
        this.seed = seed;
        this.phase = phase;
        this.since = since;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    public float radius() { return radius; }
    /** The middle of the cloud on its floor, from this block's corner. */
    public Vec3 centre() { return centre; }
    public long seed() { return seed; }
    public byte phase() { return phase; }
    public long since() { return since; }
    public int revision() { return revision; }
    public int floor() { return floor; }
    public int half() { return half; }
    public int cornerX() { return cornerX; }
    public int cornerZ() { return cornerZ; }

    /** How high the column over the block at (x, z), counted from this block, holds: in blocks over the floor, 0 for none. */
    public float top(int x, int z) {
        int w = 2 * half + 1, dx = x - cornerX, dz = z - cornerZ;
        return dx < 0 || dz < 0 || dx >= w || dz >= w ? 0 : tops[dz * w + dx] / 16f;
    }

    public Look look() {
        if (look == null) look = looks.apply(this);
        return look;
    }

    void clientTick() {
        Look l = look();
        if (l != null) l.tick(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("radius", radius);
        tag.putDouble("x", centre.x);
        tag.putDouble("y", centre.y);
        tag.putDouble("z", centre.z);
        tag.putIntArray("grid", new int[]{cornerX, cornerZ, half, floor});
        tag.putByteArray("tops", tops);
        tag.putLong("seed", seed);
        tag.putByte("phase", phase);
        tag.putLong("since", since);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var before = java.util.List.of(radius, centre, seed, floor, cornerX, cornerZ, java.util.Arrays.hashCode(tops));
        radius = tag.getFloat("radius");
        centre = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
        int[] grid = tag.getIntArray("grid");
        byte[] t = tag.getByteArray("tops");
        if (grid.length == 4 && t.length == (2 * grid[2] + 1) * (2 * grid[2] + 1)) {
            cornerX = grid[0];
            cornerZ = grid[1];
            half = grid[2];
            floor = grid[3];
            tops = t;
        }
        seed = tag.getLong("seed");
        phase = tag.getByte("phase");
        since = tag.getLong("since");
        if (!before.equals(java.util.List.of(radius, centre, seed, floor, cornerX, cornerZ, java.util.Arrays.hashCode(tops)))) revision++;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
