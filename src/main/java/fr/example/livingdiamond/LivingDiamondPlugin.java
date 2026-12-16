package fr.example.livingdiamond;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class LivingDiamondPlugin extends JavaPlugin implements Listener {
    private final List<Task> tasks = new ArrayList<>();
    private double chance = 1.0;
    private BukkitRunnable ticker;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        chance = Math.max(0.0, Math.min(1.0, getConfig().getDouble("chance", 1.0)));
        getServer().getPluginManager().registerEvents(this, this);

        ticker = new BukkitRunnable() {
            @Override
            public void run() {
                Iterator<Task> iterator = tasks.iterator();
                while (iterator.hasNext()) {
                    if (iterator.next().tick()) {
                        iterator.remove();
                    }
                }
            }
        };
        ticker.runTaskTimer(this, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (ticker != null) {
            ticker.cancel();
        }
        for (Task task : tasks) {
            task.diamond.remove();
        }
        tasks.clear();
    }

    @EventHandler
    public void onDiamondOreBreak(BlockBreakEvent event) {
        if (event.isCancelled()) {
            return;
        }

        Material material = event.getBlock().getType();
        if (material != Material.DIAMOND_ORE && material != Material.DEEPSLATE_DIAMOND_ORE) {
            return;
        }
        if (Math.random() >= chance) {
            return;
        }

        Player player = event.getPlayer();
        event.setCancelled(true);
        event.setDropItems(false);
        event.setExpToDrop(0);
        event.getBlock().setType(Material.AIR, false);

        Task task = Task.create(this, player, event.getBlock().getLocation().add(0.5, 0.5, 0.5));
        if (task != null) {
            tasks.add(task);
        }
    }

    private enum Phase {
        APPROACH,
        PUSH,
        FAREWELL
    }

    private static final class Task {
        private final Player player;
        private final Allay diamond;
        private Phase phase = Phase.APPROACH;
        private int ticks;
        private int phaseStart;
        private Location hole;

        private Task(Player player, Allay diamond) {
            this.player = player;
            this.diamond = diamond;
        }

        static Task create(LivingDiamondPlugin plugin, Player player, Location origin) {
            Allay diamond = plugin.getServer().getWorlds().isEmpty()
                    ? null
                    : origin.getWorld().spawn(origin, Allay.class);
            if (diamond == null) {
                return null;
            }

            diamond.setAI(false);
            diamond.setGravity(false);
            diamond.setInvulnerable(true);
            diamond.setSilent(true);
            diamond.setPersistent(true);
            diamond.customName(Component.text("Diamant vivant"));
            diamond.setCustomNameVisible(true);
            if (diamond.getEquipment() != null) {
                diamond.getEquipment().setItemInMainHand(new ItemStack(Material.DIAMOND));
            }

            origin.getWorld().playSound(origin, Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM, 1.5f, 0.6f);
            return new Task(player, diamond);
        }

        boolean tick() {
            if (!player.isValid() || !diamond.isValid()
                    || player.getWorld() != diamond.getWorld()) {
                diamond.remove();
                return true;
            }

            ticks++;
            switch (phase) {
                case APPROACH:
                    approach();
                    break;
                case PUSH:
                    push();
                    break;
                case FAREWELL:
                    return farewell();
            }
            return false;
        }

        private void approach() {
            Location target = player.getLocation().add(0.0, 1.0, 0.0);
            Location position = diamond.getLocation();
            Vector delta = target.toVector().subtract(position.toVector());
            double distance = delta.length();

            if (distance <= 1.4 || ticks > 60) {
                punch();
                return;
            }

            Vector step = delta.normalize().multiply(Math.min(0.4, distance - 1.2));
            diamond.teleport(position.add(step));
        }

        private void punch() {
            double dx = player.getLocation().getX() - diamond.getLocation().getX();
            double dz = player.getLocation().getZ() - diamond.getLocation().getZ();
            int holeX;
            int holeZ;
            if (Math.abs(dx) > Math.abs(dz)) {
                holeX = dx > 0 ? 1 : -1;
                holeZ = 0;
            } else {
                holeX = 0;
                holeZ = dz > 0 ? 1 : -1;
            }

            Block feet = player.getLocation().getBlock();
            Block holeBlock = feet.getRelative(holeX, 0, holeZ);
            hole = holeBlock.getLocation().add(0.5, 0.0, 0.5);

            for (int dy = -2; dy <= 1; dy++) {
                setBlock(holeBlock.getRelative(0, dy, 0), Material.AIR);
            }
            setBlock(holeBlock.getRelative(0, -3, 0), Material.BEDROCK);

            for (int dxWall = -1; dxWall <= 1; dxWall++) {
                for (int dzWall = -1; dzWall <= 1; dzWall++) {
                    if (dxWall == 0 && dzWall == 0) {
                        continue;
                    }
                    if (dxWall != 0 && dzWall != 0) {
                        continue;
                    }
                    for (int dy = -2; dy <= -1; dy++) {
                        setBlock(holeBlock.getRelative(dxWall, dy, dzWall), Material.BEDROCK);
                    }
                }
            }

            Location playerLocation = player.getLocation();
            player.getWorld().playSound(playerLocation, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.5f, 0.8f);
            player.getWorld().spawnParticle(Particle.CRIT, playerLocation.add(0.0, 1.0, 0.0),
                    15, 0.3, 0.3, 0.3, 0.2);
            player.damage(1.0, diamond);
            player.setVelocity(new Vector(holeX * 0.9, 0.3, holeZ * 0.9));

            phase = Phase.PUSH;
            phaseStart = ticks;
        }

        private void push() {
            Location center = hole.clone();
            center.setY(player.getLocation().getY());
            Location playerLocation = player.getLocation();

            boolean inHoleColumn =
                    playerLocation.getBlockX() == hole.getBlockX()
                            && playerLocation.getBlockZ() == hole.getBlockZ();
            if (inHoleColumn) {
                phase = Phase.FAREWELL;
                phaseStart = ticks;
                return;
            }

            if (ticks - phaseStart > 30) {
                Location teleportLocation = hole.clone();
                teleportLocation.setY(playerLocation.getY());
                player.teleport(teleportLocation);
                phase = Phase.FAREWELL;
                phaseStart = ticks;
                return;
            }

            Vector toHole = hole.toVector().setY(playerLocation.toVector().getY())
                    .subtract(playerLocation.toVector());
            toHole.setY(0.0);
            if (toHole.lengthSquared() > 1.0E-4) {
                Vector horizontal = toHole.normalize().multiply(0.28);
                player.setVelocity(new Vector(horizontal.getX(),
                        player.getVelocity().getY(), horizontal.getZ()));
            }
        }

        private boolean farewell() {
            if (ticks - phaseStart < 20) {
                diamond.setRotation(diamond.getLocation().getYaw(),
                        diamond.getLocation().getPitch());
                return false;
            }

            Location position = diamond.getLocation();
            org.bukkit.World world = diamond.getWorld();
            world.spawnParticle(Particle.POOF, position,
                    20, 0.3, 0.3, 0.3, 0.05);
            world.playSound(position, Sound.ENTITY_ALLAY_DEATH,
                    1.0f, 0.7f);
            diamond.remove();

            Location diamondDrop = hole.clone();
            diamondDrop.setY(hole.getBlockY() - 2 + 0.3);
            world.dropItemNaturally(diamondDrop, new ItemStack(Material.DIAMOND));
            player.sendActionBar(Component.text("Le diamant te souhaite bon courage..."));
            return true;
        }

        private void setBlock(Block block, Material material) {
            if (block.getY() >= block.getWorld().getMinHeight()
                    && block.getY() <= block.getWorld().getMaxHeight()) {
                block.setType(material, false);
            }
        }
    }
}
