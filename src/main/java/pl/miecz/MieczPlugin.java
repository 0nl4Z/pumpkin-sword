package pl.miecz;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class MieczPlugin extends JavaPlugin implements Listener {

    private NamespacedKey key;
    private final Map<UUID, Integer> endTick = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        key = new NamespacedKey(this, "miecz_dyniowy");
        getServer().getPluginManager().registerEvents(this, this);
    }

    private ItemStack sword() {
        ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Miecz Dyniowy", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.addEnchant(Enchantment.SHARPNESS, 5, true);
        meta.addEnchant(Enchantment.LOOTING, 3, true);
        meta.addEnchant(Enchantment.FIRE_ASPECT, 2, true);
        meta.addEnchant(Enchantment.SWEEPING_EDGE, 3, true);
        meta.addEnchant(Enchantment.UNBREAKING, 3, true);
        meta.addEnchant(Enchantment.MENDING, 1, true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player attacker) || !(e.getEntity() instanceof Player victim)) return;

        ItemStack hand = attacker.getInventory().getItemInMainHand();
        if (!hand.hasItemMeta() || !hand.getItemMeta().getPersistentDataContainer().has(key)) return;
        if (ThreadLocalRandom.current().nextDouble(100) >= getConfig().getDouble("szansa")) return;

        UUID id = victim.getUniqueId();
        boolean active = endTick.containsKey(id);
        endTick.put(id, Bukkit.getCurrentTick() + getConfig().getInt("sekundy") * 20);
        if (active) return; // tylko przedluz czas

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!victim.isOnline() || victim.isDead() || Bukkit.getCurrentTick() >= endTick.get(id)) {
                    endTick.remove(id);
                    if (victim.isOnline()) {
                        victim.sendEquipmentChange(victim, EquipmentSlot.HEAD, victim.getInventory().getHelmet());
                        victim.updateInventory();
                    }
                    cancel();
                    return;
                }
                // tylko obraz u ofiary, prawdziwy helm zostaje na miejscu
                victim.sendEquipmentChange(victim, EquipmentSlot.HEAD, new ItemStack(Material.CARVED_PUMPKIN));
            }
        }.runTaskTimer(this, 0L, 5L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player p) p.getInventory().addItem(sword());
        return true;
    }
}
