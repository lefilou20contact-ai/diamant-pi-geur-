package fr.example.livingdiamond;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Mod 100 % côté serveur (aucune installation requise chez les joueurs).
 *
 * Quand un joueur mine un minerai de diamant, il prend vie (un Allay qui tient un diamant),
 * vole jusqu'au joueur, lui met un coup et le pousse dans un trou de 2 blocs de profondeur
 * entouré de bedrock. Impossible d'en sortir sans poser de blocs.
 */
public class LivingDiamondMod implements ModInitializer {

    /** Probabilité que le diamant prenne vie (1.0 = toujours). */
    private static final double CHANCE = 1.0;

    private static final List<Task> TASKS = new ArrayList<>();

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer sp)) {
                return true;
            }
            if (!(state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE))
                    || level.getRandom().nextDouble() >= CHANCE) {
                return true;
            }

            // On casse le bloc nous-mêmes, sans drop : le diamant "s'échappe" vivant.
            serverLevel.destroyBlock(pos, false, sp);
            Task task = Task.create(serverLevel, sp, pos);
            if (task != null) {
                TASKS.add(task);
            }
            return false; // annule le cassage vanilla (qui aurait donné le drop)
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Iterator<Task> it = TASKS.iterator();
            while (it.hasNext()) {
                if (it.next().tick()) {
                    it.remove();
                }
            }
        });

        // Évite de laisser des Allays orphelins si le serveur s'arrête en pleine animation
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            TASKS.forEach(t -> t.diamond.discard());
            TASKS.clear();
        });
    }

    private enum Phase { APPROACH, PUSH, FAREWELL }

    private static final class Task {
        final ServerLevel level;
        final ServerPlayer player;
        final Allay diamond;
        Phase phase = Phase.APPROACH;
        int t = 0;
        int phaseStart = 0;
        BlockPos hole;
        int holeFloorY;

        private Task(ServerLevel level, ServerPlayer player, Allay diamond) {
            this.level = level;
            this.player = player;
            this.diamond = diamond;
        }

        static Task create(ServerLevel level, ServerPlayer player, BlockPos origin) {
            EntityType<?> allayType = BuiltInRegistries.ENTITY_TYPE
                    .get(ResourceLocation.withDefaultNamespace("allay"))
                    .orElse(null);
            if (allayType == null) {
                return null;
            }
            Entity entity = allayType.create(level, EntitySpawnReason.COMMAND);
            if (!(entity instanceof Allay diamond)) {
                return null;
            }
            diamond.snapTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5, 0, 0);
            diamond.setNoAi(true);
            diamond.setNoGravity(true);
            diamond.setSilent(true);
            diamond.setPersistenceRequired();
            diamond.setCustomName(Component.literal("Diamant vivant"));
            diamond.setCustomNameVisible(true);
            diamond.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
            level.addFreshEntity(diamond);

            level.playSound(null, origin, SoundEvents.ALLAY_AMBIENT_WITH_ITEM, SoundSource.HOSTILE, 1.5f, 0.6f);
            return new Task(level, player, diamond);
        }

        /** @return true quand la tâche est terminée. */
        boolean tick() {
            if (player.isRemoved() || !player.isAlive() || player.level() != level || diamond.isRemoved()) {
                diamond.discard();
                return true;
            }
            t++;

            switch (phase) {
                case APPROACH -> approach();
                case PUSH -> push();
                case FAREWELL -> {
                    return farewell();
                }
            }
            return false;
        }

        private void approach() {
            Vec3 target = player.position().add(0, 1.0, 0);
            Vec3 pos = diamond.position();
            Vec3 delta = target.subtract(pos);
            double dist = delta.length();

            diamond.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());

            if (dist <= 1.4 || t > 60) {
                punch();
                return;
            }
            Vec3 step = delta.normalize().scale(Math.min(0.4, dist - 1.2));
            diamond.snapTo(pos.x + step.x, pos.y + step.y, pos.z + step.z,
                    diamond.getYRot(), diamond.getXRot());
        }

        private static Direction horizontalDirection(double dx, double dz) {
            if (Math.abs(dx) > Math.abs(dz)) {
                return dx > 0 ? Direction.EAST : Direction.WEST;
            }
            return dz > 0 ? Direction.SOUTH : Direction.NORTH;
        }

        private void set(BlockPos pos, BlockState state) {
            if (!level.isOutsideBuildHeight(pos)) {
                level.setBlock(pos, state, 3);
            }
        }

        private void punch() {
            Vec3 d = player.position().subtract(diamond.position());
            Direction dir = horizontalDirection(d.x, d.z);

            BlockPos feet = player.blockPosition();
            int y0 = feet.getY();
            hole = feet.relative(dir);
            holeFloorY = y0 - 2;

            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState bedrock = Blocks.BEDROCK.defaultBlockState();

            // Colonne du trou : 2 blocs d'air au niveau du joueur + 2 blocs de profondeur
            for (int dy = -2; dy <= 1; dy++) {
                set(hole.atY(y0 + dy), air);
            }
            // Fond en bedrock
            set(hole.atY(y0 - 3), bedrock);
            // Parois en bedrock sur les 2 blocs de profondeur (y0-1 et y0-2)
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos wall = hole.relative(side);
                for (int dy = -2; dy <= -1; dy++) {
                    set(wall.atY(y0 + dy), bedrock);
                }
            }

            // Le coup
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 1.5f, 0.8f);
            level.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1, player.getZ(), 15, 0.3, 0.3, 0.3, 0.2);
            player.hurtServer(level, level.damageSources().mobAttack(diamond), 1.0f);
            launch(dir.getStepX() * 0.9, 0.3, dir.getStepZ() * 0.9);

            phase = Phase.PUSH;
            phaseStart = t;
        }

        private void launch(double x, double y, double z) {
            player.setDeltaMovement(x, y, z);
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }

        private void push() {
            Vec3 center = Vec3.atBottomCenterOf(hole);
            BlockPos pp = player.blockPosition();

            boolean inHoleColumn = pp.getX() == hole.getX() && pp.getZ() == hole.getZ();
            if (inHoleColumn) {
                phase = Phase.FAREWELL;
                phaseStart = t;
                return;
            }
            // Sécurité : si le joueur n'y est pas après 1,5 s, on le téléporte au-dessus du trou
            if (t - phaseStart > 30) {
                player.connection.teleport(center.x, player.getY(), center.z, player.getYRot(), player.getXRot());
                phase = Phase.FAREWELL;
                phaseStart = t;
                return;
            }
            // Petit "guidage" pour garantir que le joueur tombe bien dans le trou
            Vec3 toHole = center.subtract(player.position());
            Vec3 h = new Vec3(toHole.x, 0, toHole.z);
            if (h.lengthSqr() > 1.0E-4) {
                h = h.normalize().scale(0.28);
                launch(h.x, player.getDeltaMovement().y, h.z);
            }
        }

        private boolean farewell() {
            if (t - phaseStart < 20) {
                // Le diamant reste à flotter au bord du trou et regarde le joueur
                diamond.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                return false;
            }
            Vec3 p = diamond.position();
            level.sendParticles(ParticleTypes.POOF, p.x, p.y, p.z, 20, 0.3, 0.3, 0.3, 0.05);
            level.playSound(null, diamond.blockPosition(), SoundEvents.ALLAY_DEATH, SoundSource.HOSTILE, 1.0f, 0.7f);
            diamond.discard();

            // Il te laisse le diamant au fond du trou
            Vec3 c = Vec3.atBottomCenterOf(hole.atY(holeFloorY));
            level.addFreshEntity(new ItemEntity(level, c.x, c.y + 0.3, c.z, new ItemStack(Items.DIAMOND)));
            player.sendSystemMessage(Component.literal("Le diamant te souhaite bon courage..."), true);
            return true;
        }
    }
}
