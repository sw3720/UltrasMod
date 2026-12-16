package kr.ultrasmod;

import kr.ultrasmod.block.SupporterFlagBlock;
import kr.ultrasmod.client.FlagArtScreen;
import kr.ultrasmod.client.FlagPoleBlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.ActionResult;

public class UltrasModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BlockEntityRendererFactories.register(UltrasMod.FLAG_POLE_BLOCK_ENTITY, FlagPoleBlockEntityRenderer::new);

        registerFlareParticles();

        // Keep the in-game flag and banner design editor available.
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClient) return ActionResult.PASS;
            if (!player.getStackInHand(hand).isOf(UltrasMod.DESIGN_PALETTE)) return ActionResult.PASS;

            var state = world.getBlockState(hitResult.getBlockPos());
            boolean flag = state.isOf(UltrasMod.SUPPORTER_FLAG_BLOCK);
            boolean banner = state.isOf(UltrasMod.SUPPORTER_BANNER_BLOCK);
            if (!flag && !banner) return ActionResult.PASS;

            int designId = state.get(SupporterFlagBlock.DESIGN);
            if (flag && world.getBlockEntity(hitResult.getBlockPos())
                    instanceof kr.ultrasmod.block.entity.FlagPoleBlockEntity flagEntity) {
                designId = Math.floorMod(flagEntity.getCustomDesignId(), 64);
            }
            MinecraftClient.getInstance().setScreen(new FlagArtScreen(banner, designId, hitResult.getBlockPos()));
            return ActionResult.SUCCESS;
        });
    }

    /** Registers the mod's original soft-smoke and hot-core sprites. */
    private static void registerFlareParticles() {
        ParticleFactoryRegistry registry = ParticleFactoryRegistry.getInstance();
        registry.register(UltrasMod.RED_FLARE_SMOKE,
                sprites -> new FlareParticleFactory(sprites, FlareParticleStyle.RED_SMOKE));
        registry.register(UltrasMod.RED_FLARE_ASH,
                sprites -> new FlareParticleFactory(sprites, FlareParticleStyle.ASH_SMOKE));
        registry.register(UltrasMod.RED_FLARE_CORE,
                sprites -> new FlareParticleFactory(sprites, FlareParticleStyle.HOT_CORE));
    }

    private enum FlareParticleStyle {
        RED_SMOKE(1.00f, 0.035f, 0.065f, 0.76f, 0.95f, 68, 1.65f, 0.014, 0.0008, 0.92f),
        ASH_SMOKE(0.28f, 0.25f, 0.25f, 0.58f, 1.35f, 86, 2.20f, 0.010, 0.0005, 0.94f),
        HOT_CORE(1.00f, 0.42f, 0.12f, 0.88f, 0.42f, 9, 0.18f, 0.006, 0.0002, 0.80f);

        private final float red, green, blue, alpha, startScale;
        private final int lifetime;
        private final float growth;
        private final double rise, sway;
        private final float fadePower;

        FlareParticleStyle(float red, float green, float blue, float alpha, float startScale,
                           int lifetime, float growth, double rise, double sway, float fadePower) {
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
            this.startScale = startScale;
            this.lifetime = lifetime;
            this.growth = growth;
            this.rise = rise;
            this.sway = sway;
            this.fadePower = fadePower;
        }
    }

    private static final class FlareParticleFactory implements ParticleFactory<SimpleParticleType> {
        private final SpriteProvider sprites;
        private final FlareParticleStyle style;

        private FlareParticleFactory(SpriteProvider sprites, FlareParticleStyle style) {
            this.sprites = sprites;
            this.style = style;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientWorld world,
                                       double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            return new FlareParticle(world, x, y, z, velocityX, velocityY, velocityZ, sprites, style);
        }
    }

    /** Custom translucent sprite particle: softly billowing smoke or a short hot glow. */
    private static final class FlareParticle extends SpriteBillboardParticle {
        private final SpriteProvider sprites;
        private final FlareParticleStyle style;
        private final float initialScale;
        private final float phase;

        private FlareParticle(ClientWorld world, double x, double y, double z,
                              double velocityX, double velocityY, double velocityZ,
                              SpriteProvider sprites, FlareParticleStyle style) {
            super(world, x, y, z, velocityX, velocityY, velocityZ);
            this.sprites = sprites;
            this.style = style;
            this.initialScale = style.startScale * (0.82f + this.random.nextFloat() * 0.36f);
            this.phase = this.random.nextFloat() * 6.2831855f;

            this.maxAge = style.lifetime + this.random.nextInt(Math.max(1, style.lifetime / 5));
            this.gravityStrength = -0.012f;
            this.velocityMultiplier = style == FlareParticleStyle.HOT_CORE ? 0.86f : 0.965f;
            this.collidesWithWorld = false;
            this.velocityX = velocityX * 0.24 + (this.random.nextDouble() - 0.5) * 0.006;
            this.velocityY = Math.max(style.rise, Math.abs(velocityY) * 0.30 + style.rise);
            this.velocityZ = velocityZ * 0.24 + (this.random.nextDouble() - 0.5) * 0.006;

            this.setSprite(sprites);
            this.setColor(style.red, style.green, style.blue);
            this.setAlpha(style.alpha);
            this.setBoundingBoxSpacing(0.75f, 0.75f);
            this.scale(initialScale);
        }

        @Override
        public void tick() {
            super.tick();
            if (this.dead) return;

            this.setSpriteForAge(sprites);
            float progress = Math.min(1.0f, this.age / (float) this.maxAge);
            this.scale = initialScale * (0.78f + progress * style.growth);
            this.setAlpha(style.alpha * (float) Math.pow(1.0f - progress, style.fadePower));

            // Gentle turbulence replaces the explosive radial motion of firework particles.
            this.velocityX += Math.sin((this.age + phase) * 0.075) * style.sway;
            this.velocityZ += Math.cos((this.age + phase) * 0.068) * style.sway;
            if (style != FlareParticleStyle.HOT_CORE) {
                this.velocityY = Math.max(this.velocityY, style.rise * 0.72);
            }
        }

        @Override
        public ParticleTextureSheet getType() {
            return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

}
