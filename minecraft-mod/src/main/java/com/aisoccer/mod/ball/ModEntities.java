package com.aisoccer.mod.ball;

import com.aisoccer.mod.AiSoccerMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** Registers the custom entity types added by this Mod (currently just the ball, Milestone 1). */
public final class ModEntities {
    /**
     * Dimensions match vanilla {@code EntityType.SLIME}'s builder size; the actual runtime hitbox
     * is scaled down from this by {@code Slime#getDimensions} based on slime "size" (fixed to 1 in
     * {@link BallEntity}), giving the same small (~0.51 block) hitbox as a size-1 vanilla slime.
     */
    private static final EntityDimensions DIMENSIONS = EntityDimensions.scalable(2.04f, 2.04f);

    public static final EntityType<BallEntity> BALL = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            AiSoccerMod.id("ball"),
            FabricEntityTypeBuilder.create(MobCategory.MISC, BallEntity::new)
                    .dimensions(DIMENSIONS)
                    .trackRangeChunks(6)
                    .build());

    private ModEntities() {
    }

    /** Must be called from mod init (not server start) so default attributes exist before any spawn. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BALL, BallEntity.createAttributes());
    }
}
