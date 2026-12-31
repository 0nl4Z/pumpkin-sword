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
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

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

        putPumpkin(victim);
    }

    private void putPumpkin(Player p) {
        UUID id = p.getUniqueId();
        boolean active = p.getPersistentDataContainer().has(savedKey());
        endTick.put(id, Bukkit.getCurrentTick() + getConfig().getInt("sekundy") * 20);
        if (!active) {
            ItemStack helmet = p.getInventory().getHelmet();
            // zapis w danych gracza, zeby helm nie zginal po crashu
            p.getPersistentDataContainer().set(savedKey(), PersistentDataType.BYTE_ARRAY,
                    helmet == null || helmet.isEmpty() ? new byte[0] : helmet.serializeAsBytes());
            ItemStack pumpkin = new ItemStack(Material.CARVED_PUMPKIN);
            ItemMeta meta = pumpkin.getItemMeta();
            meta.addEnchant(Enchantment.BINDING_CURSE, 1, true);
            meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            pumpkin.setItemMeta(meta);
            p.getInventory().setHelmet(pumpkin);
        }
        int expected = endTick.get(id);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            // kolejne trafienie przedluza czas, wtedy starszy timer nic nie robi
            if (p.isOnline() && endTick.getOrDefault(id, -1) == expected) restore(p);
        }, getConfig().getInt("sekundy") * 20L);
    }

    private NamespacedKey savedKey() {
        return new NamespacedKey(this, "helm");
    }

    private boolean isPumpkin(ItemStack item) {
        return item != null && item.getType() == Material.CARVED_PUMPKIN && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key);
    }

    private ItemStack takeSaved(Player p) {
        byte[] data = p.getPersistentDataContainer().get(savedKey(), PersistentDataType.BYTE_ARRAY);
        p.getPersistentDataContainer().remove(savedKey());
        endTick.remove(p.getUniqueId());
        return data == null || data.length == 0 ? null : ItemStack.deserializeBytes(data);
    }

    private void restore(Player p) {
        if (!p.getPersistentDataContainer().has(savedKey())) return;
        ItemStack old = takeSaved(p);
        ItemStack current = p.getInventory().getHelmet();
        if (isPumpkin(current) || current == null || current.isEmpty()) {
            p.getInventory().setHelmet(old);
        } else if (old != null) {
            p.getInventory().addItem(old).values()
                    .forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!p.getPersistentDataContainer().has(savedKey())) return;
        if (e.getKeepInventory()) {
            restore(p);
            return;
        }
        e.getDrops().removeIf(this::isPumpkin);
        ItemStack old = takeSaved(p);
        if (old != null && !old.containsEnchantment(Enchantment.VANISHING_CURSE)) e.getDrops().add(old);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        restore(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        restore(e.getPlayer());
    }

    @Override
    public void onDisable() {
        Bukkit.getOnlinePlayers().forEach(this::restore);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player p) p.getInventory().addItem(sword());
        return true;
    }
}
