package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.entity.Witnesses;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.ElementLook;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Holds a plate's drawing and keeps one spell going from it while the plate stays where it was put. Only spells that
 * last while their glyph is whole fit on a plate; anything else fizzles once and the plate stays dark until it is
 * switched off and on again or picked up.
 */
public class GlyphPlateBlockEntity extends BlockEntity {
    private static final int RETRY_TICKS = 20;

    private Page page = Page.EMPTY;
    private UUID owner;
    /** The player's switch. Plates a player sets down start off ({@link #placedByPlayer}); those a structure lays shine. */
    private boolean on = true;
    /** The glyph fizzled or misfired: dark until switched again. */
    private boolean spent;
    /** It has shone once, so later wakings (a restart, a reloaded chunk) are quiet and cannot misfire. */
    private boolean woke;
    /** The glow colour of the running spell for the renderer, 0 when dark. */
    private int color;
    /** A combat glyph resting between bursts: drawn dimly lit (see {@link ActiveSpell#cycles}). */
    private boolean cooling;

    private ActiveSpell spell;
    private int retry;

    public GlyphPlateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.GLYPH_PLATE_BE.get(), pos, state);
    }

    public Page page() {
        return page;
    }

    public int color() {
        return color;
    }

    public boolean cooling() {
        return cooling;
    }

    public ActiveSpell spell() {
        return spell;
    }

    public boolean spent() {
        return spent;
    }

    public void setOwner(UUID who) {
        owner = who;
        setChanged();
    }

    public void setPage(Page p) {
        douse();
        page = p == null ? Page.EMPTY : p;
        spent = false;
        woke = false;
        sync();
    }

    /** Flips the player's switch; switching back on also gives a spent glyph another try. */
    /** Whether the plate is switched on (its ring closed); off, the ring's gate is drawn slid out. */
    public boolean on() {
        return on;
    }

    /** A plate a player has just set down starts switched off: it lights only when its owner closes the ring. */
    public void placedByPlayer() {
        on = false;
        douse();
        sync();
    }

    public boolean toggle() {
        on = !on;
        spent = false;
        retry = 0;
        if (!on) douse();
        sync();
        return on;
    }

    /** Whether a spell fits on a plate: only spells that last while their glyph is whole, and no forbidden magic. */
    public static boolean fits(SpellProgram p) {
        if (p.duration() < SpellCompiler.WHILE_WHOLE) return false;
        if (p.form() == Form.PETRIFY || p.form() == Form.OBLIVION || p.form() == Form.CURSE) return false;
        return !(p.form() == Form.CENTER_SIGN && p.centerSign() == SignType.WINDOW);
    }

    /** The light a running plate spell gives off: the brightest Lantern among the spell and its layers. */
    public static int lightOf(SpellProgram p) {
        int l = ActiveSpell.lanternLight(p);
        for (SpellProgram layer : p.layers()) l = Math.max(l, ActiveSpell.lanternLight(layer));
        return l;
    }

    void serverTick(BlockState state) {
        if (!(level instanceof ServerLevel sl)) return;
        if (spell != null && spell.stopped()) {
            spell = null;
            spent = true;
            color = 0;
            sync();
        }
        if (!on || spent || page.isEmpty()) {
            if (spell != null) douse();
            show(state, false, 0);
            return;
        }
        if (spell == null) {
            if (retry-- > 0) return;
            retry = RETRY_TICKS;
            wake(sl, state);
            return;
        }
        if ((sl.getGameTime() + worldPosition.asLong()) % 4 == 0) {
            if (spell.cooling() != cooling) {
                cooling = spell.cooling();
                sync();
            }
            boolean shining = !spell.waiting() && !cooling;
            show(state, shining, shining ? lightOf(spell.program) : 0);
        }
    }

    private void wake(ServerLevel sl, BlockState state) {
        if (!woke && owner != null && sl.getServer().getPlayerList().getPlayer(owner) instanceof ServerPlayer sp
                && com.fimkov.witchsatelier.entity.MemoryFog.active(sp) && com.fimkov.witchsatelier.entity.Forgetting.forbidden(page)) {
            // the rite of forgetting: set down in the fog, a forbidden glyph slips from memory and leaves a flower
            page = Page.EMPTY;
            spent = true;
            com.fimkov.witchsatelier.entity.MemoryFog.bloom(sl, GlyphPlateBlock.faceCenter(worldPosition, state));
            sync();
            return;
        }
        Direction out = GlyphPlateBlock.outward(state);
        ActiveSpell s = wakeSpell(sl, page, owner, woke, GlyphPlateBlock.frame(state), GlyphPlateBlock.faceCenter(worldPosition, state),
                SurfacePlane.of(worldPosition.relative(out.getOpposite()), out));
        if (s == null) {
            spent = true;
            sync();
            return;
        }
        spell = s;
        color = ElementLook.color(s.program.element(), s.program.centerSign()) & 0xFFFFFF;
        woke = true;
        sync();
    }

    /**
     * Wakes a plate's glyph into a running spell: for a plate in place, and for one riding a Create contraption alike.
     * {@code face} is the middle of the plate's drawn face and {@code frame} its axes, both as they are in the world now;
     * a plate that has never shone before ({@code woke} false) may misfire, and its owner sees it. Returns null when the
     * glyph cannot be read or does not fit on a plate (it fizzles then): the plate is spent.
     */
    public static ActiveSpell wakeSpell(ServerLevel sl, Page page, @Nullable UUID owner, boolean woke, GlyphPlateBlock.Frame frame,
                                        Vec3 face, SurfacePlane plane) {
        GlyphReading r = PageService.readPlate(page);
        if (r == null) return null;
        Pt c = r.ring().center();
        Vec3 origin = face.add(frame.planeVector(c.x() * GlyphPlateBlock.DRAW_SCALE, c.y() * GlyphPlateBlock.DRAW_SCALE))
                .add(frame.normal().scale(0.01));
        double[] ink = PageService.inkOf(page, r);
        SpellProgram program = SpellCompiler.compile(r, frame, origin, PageKind.PLATE.scale, ink[0], ink[1], ink[2]);
        if (ArcaneLensBlock.near(sl, origin)) program = program.amplified(ArcaneLensBlock.AMPLIFY);
        if (!fits(program)) {
            GlyphService.fizzle(sl, origin, frame, 0.3);
            return null;
        }
        ActiveSpell s = GlyphService.startSpell(sl, plane, program, owner, false);
        s.frame = frame;
        s.onPlate = true;
        s.cycles = true;
        s.quiet = woke;
        s.bloodInk = PageService.inBlood(page, r);
        s.ringRadius = r.ring().radius() * PageKind.PLATE.scale;
        if (!woke && owner != null && sl.getPlayerByUUID(owner) instanceof ServerPlayer sp && sp.distanceToSqr(origin) < 64 * 64) {
            Witnesses.saw(sp);
            MagicTrigger.cast(sp, program, "plate");
            if (lightOf(program) > 0) MagicTrigger.fire(sp, "lamplighter");
        }
        return s;
    }

    /** Stops the plate's spell, if it has one running. */
    public void douse() {
        if (spell != null && level instanceof ServerLevel sl) GlyphService.stop(sl, spell);
        spell = null;
        color = 0;
        cooling = false;
        if (level != null && !level.isClientSide) show(getBlockState(), false, 0);
    }

    private void show(BlockState state, boolean lit, int light) {
        if (level == null || !state.is(ModBlocks.GLYPH_PLATE.get())) return;
        if (state.getValue(GlyphPlateBlock.LIT) == lit && state.getValue(GlyphPlateBlock.LIGHT) == light) return;
        level.setBlock(worldPosition, state.setValue(GlyphPlateBlock.LIT, lit).setValue(GlyphPlateBlock.LIGHT, light), 3);
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void setRemoved() {
        if (spell != null && level instanceof ServerLevel sl) GlyphService.stop(sl, spell);
        spell = null;
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (spell != null && level instanceof ServerLevel sl) GlyphService.stop(sl, spell);
        spell = null;
        super.onChunkUnloaded();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        Page.CODEC.encodeStart(NbtOps.INSTANCE, page).ifSuccess(t -> tag.put("page", t));
        if (owner != null) tag.putUUID("owner", owner);
        tag.putBoolean("on", on);
        tag.putBoolean("spent", spent);
        tag.putBoolean("woke", woke);
        tag.putInt("color", color);
        tag.putBoolean("cooling", cooling);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        Saved saved = Saved.read(tag);
        page = saved.page();
        owner = saved.owner();
        on = saved.on();
        spent = saved.spent();
        woke = saved.woke();
        color = tag.getInt("color");
        cooling = tag.getBoolean("cooling");
    }

    /**
     * What a plate keeps of itself in its saved data, read without a block entity: a plate riding a Create contraption
     * is only that data until it is set down again.
     */
    public record Saved(Page page, @Nullable UUID owner, boolean on, boolean spent, boolean woke) {
        public static Saved read(CompoundTag tag) {
            Page page = tag.contains("page") ? Page.CODEC.parse(NbtOps.INSTANCE, tag.get("page")).result().orElse(Page.EMPTY) : Page.EMPTY;
            return new Saved(page, tag.hasUUID("owner") ? tag.getUUID("owner") : null, !tag.contains("on") || tag.getBoolean("on"),
                    tag.getBoolean("spent"), tag.getBoolean("woke"));
        }

        /** Marks saved plate data spent (dark until switched again) or woken (it has shone once), as the block entity would save it. */
        public static void mark(CompoundTag tag, boolean spent, boolean woke) {
            if (spent) tag.putBoolean("spent", true);
            if (woke) tag.putBoolean("woke", true);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!page.isEmpty()) components.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page), 0));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        GlyphPages gp = input.get(ModComponents.GLYPH_PAGES.get());
        page = gp == null ? Page.EMPTY : gp.page(0);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("page");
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
