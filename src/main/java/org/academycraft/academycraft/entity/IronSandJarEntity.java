package org.academycraft.academycraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.item.ModItems;

/**
 * A thrown {@code iron_sand_jar} -- shatters on whatever it hits (block or entity) and lays one
 * {@code iron_sand_layer} on each cell of a {@link #SPLASH_RADIUS}-radius square centered where it
 * landed. Each target column searches up to {@link #VERTICAL_SEARCH} cells up/down for a surface so
 * uneven ground still gets covered. Rendered by vanilla's own {@code ThrownItemRenderer} (it shows the
 * jar item sprite, same as a snowball/egg).
 */
public final class IronSandJarEntity extends ThrowableItemProjectile {

    /** 1 = a 3x3 patch, i.e. up to 9 layers per jar (4 iron powder, i.e. 2 iron ingots). */
    private static final int SPLASH_RADIUS = 1;
    private static final int VERTICAL_SEARCH = 2;

    public IronSandJarEntity(EntityType<? extends IronSandJarEntity> type, Level level) {
        super(type, level);
    }

    public IronSandJarEntity(Level level, LivingEntity owner) {
        super(ModEntityTypes.IRON_SAND_JAR.get(), owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.IRON_SAND_JAR.get();
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos center = BlockPos.containing(result.getLocation());
        for (int dx = -SPLASH_RADIUS; dx <= SPLASH_RADIUS; dx++) {
            for (int dz = -SPLASH_RADIUS; dz <= SPLASH_RADIUS; dz++) {
                layColumn(level, center.offset(dx, 0, dz));
            }
        }
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 0.8f, 1.2f);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, getItem()), getX(), getY(), getZ(),
                12, 0.3, 0.3, 0.3, 0.08);
        discard();
    }

    /** Tries the landing height first, then alternates up/down -- adds a layer to the first cell that accepts one. */
    private static void layColumn(ServerLevel level, BlockPos base) {
        var layer = ModBlocks.IRON_SAND_LAYER.get();
        for (int i = 0; i <= VERTICAL_SEARCH * 2; i++) {
            int dy = (i % 2 == 0) ? -(i / 2) : (i + 1) / 2;
            if (layer.addLayer(level, base.offset(0, dy, 0))) {
                return;
            }
        }
    }
}
