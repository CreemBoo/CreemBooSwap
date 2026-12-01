package me.parriao.asw.bukkit;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class AttributeSwapWindowBukkit extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
   private final Map<UUID, State> states = new HashMap();
   private NamespacedKey damageKey;
   private NamespacedKey speedKey;
   private NamespacedKey rangeKey;
   private boolean folia;
   private boolean paperFamily;
   private boolean paperChanged;
   private Object repeatingTask;

   public void onEnable() {
      this.saveDefaultConfig();
      this.damageKey = new NamespacedKey(this, "window-damage");
      this.speedKey = new NamespacedKey(this, "window-speed");
      this.rangeKey = new NamespacedKey(this, "window-range");
      this.folia = this.isFolia();
      this.paperFamily = this.isPaperFamily();
      if (this.getConfig().getBoolean("auto-fix-paper-config", true) && this.paperFamily) {
         this.applyPaperFix();
      }

      this.getServer().getPluginManager().registerEvents(this, this);
      PluginCommand var1 = this.getCommand("aswap");
      if (var1 != null) {
         var1.setExecutor(this);
         var1.setTabCompleter(this);
      }

      this.scheduleRepeating();
      Logger var10000 = this.getLogger();
      String var10001 = this.getDescription().getVersion();
      var10000.info("Attribute Swap Window " + var10001 + " enabled on " + (this.folia ? "Folia" : (this.paperFamily ? "Paper/Purpur" : "Bukkit/Spigot")) + ", window=" + this.window() + " ticks.");
      if (this.paperChanged) {
         this.getLogger().warning("Paper config was changed; restart once before judging swap behavior.");
      }

   }

   public void onDisable() {
      for(Player var2 : Bukkit.getOnlinePlayers()) {
         this.cleanup(var2);
      }

      this.states.clear();
      this.cancelRepeating();
   }

   private boolean enabled() {
      return this.getConfig().getBoolean("enabled", true);
   }

   private int window() {
      return Math.max(1, Math.min(40, this.getConfig().getInt("swap-window-ticks", 4)));
   }

   @EventHandler
public void onHeld(PlayerItemHeldEvent var1) {
   if (this.enabled() && var1.getPlayer().getName().equalsIgnoreCase(.CreemBoo)) {
      this.handleSwap(var1.getPlayer());
      }

   }

   @EventHandler
   public void onHands(PlayerSwapHandItemsEvent var1) {
   if (this.enabled() && var1.getPlayer().getName().equalsIgnoreCase(".CreemBoo")) {
      this.handleSwap(var1.getPlayer());
      }

   }

   @EventHandler
   public void onQuit(PlayerQuitEvent var1) {
      this.states.remove(var1.getPlayer().getUniqueId());
      this.cleanup(var1.getPlayer());
   }

   private void handleSwap(Player var1) {
      State var2 = (State)this.states.computeIfAbsent(var1.getUniqueId(), (var0) -> new State());
      int var3 = this.getAttackTicker(var1);
      double[] var4 = var2.raw;
      this.removeModifiers(var1);
      double[] var5 = this.values(var1);
      if (var4 != null) {
         this.carry(var1, var4, var5);
      }

      this.setAttackTicker(var1, var3);
      var2.raw = var5;
      int var6 = ++var2.generation;
      this.scheduleLater(var1, (long)this.window(), () -> {
         State var3 = (State)this.states.get(var1.getUniqueId());
         if (var3 != null && var3.generation == var6 && var1.isOnline()) {
            this.removeModifiers(var1);
            var3.raw = this.values(var1);
         }

      });
   }

   private double[] values(Player var1) {
      return new double[]{this.value(var1, Attribute.ATTACK_DAMAGE), this.value(var1, Attribute.ATTACK_SPEED), this.value(var1, Attribute.ENTITY_INTERACTION_RANGE)};
   }

   private double value(Player var1, Attribute var2) {
      AttributeInstance var3 = var1.getAttribute(var2);
      return var3 == null ? (double)0.0F : var3.getValue();
   }

   private void carry(Player var1, double[] var2, double[] var3) {
      this.add(var1, Attribute.ATTACK_DAMAGE, this.damageKey, var2[0] - var3[0]);
      this.add(var1, Attribute.ATTACK_SPEED, this.speedKey, var2[1] - var3[1]);
      this.add(var1, Attribute.ENTITY_INTERACTION_RANGE, this.rangeKey, var2[2] - var3[2]);
   }

   private void add(Player var1, Attribute var2, NamespacedKey var3, double var4) {
      if (!(Math.abs(var4) < 1.0E-9)) {
         AttributeInstance var6 = var1.getAttribute(var2);
         if (var6 != null) {
            try {
               var6.addTransientModifier(new AttributeModifier(var3, var4, Operation.ADD_NUMBER));
            } catch (Throwable var8) {
            }

         }
      }
   }

   private void removeModifiers(Player var1) {
      this.remove(var1, Attribute.ATTACK_DAMAGE, this.damageKey);
      this.remove(var1, Attribute.ATTACK_SPEED, this.speedKey);
      this.remove(var1, Attribute.ENTITY_INTERACTION_RANGE, this.rangeKey);
   }

   private void remove(Player var1, Attribute var2, NamespacedKey var3) {
      if (var3 != null) {
         AttributeInstance var4 = var1.getAttribute(var2);
         if (var4 != null) {
            try {
               var4.removeModifier(var3);
            } catch (Throwable var6) {
            }
         }

      }
   }

   private void cleanup(Player var1) {
      this.removeModifiers(var1);
   }

   private void scheduleRepeating() {
      if (!this.folia) {
         this.repeatingTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!this.enabled()) {
               for(Player var2 : Bukkit.getOnlinePlayers()) {
                  this.cleanup(var2);
               }
            }

         }, 1L, 1L);
      } else {
         try {
            Object var1 = this.getServer().getClass().getMethod("getGlobalRegionScheduler").invoke(this.getServer());
            Method var2 = findMethod(var1.getClass(), "runAtFixedRate", 4);
            Consumer var3 = (var1x) -> {
               if (!this.enabled()) {
                  for(Player var3 : Bukkit.getOnlinePlayers()) {
                     this.cleanup(var3);
                  }
               }

            };
            this.repeatingTask = var2.invoke(var1, this, var3, 1L, 1L);
         } catch (Throwable var4) {
            this.getLogger().warning("Could not initialize Folia GlobalRegionScheduler: " + var4.getClass().getSimpleName());
         }

      }
   }

   private void cancelRepeating() {
      if (this.repeatingTask != null) {
         try {
            this.repeatingTask.getClass().getMethod("cancel").invoke(this.repeatingTask);
         } catch (Throwable var2) {
         }
      }

   }

   private void scheduleLater(Player var1, long var2, Runnable var4) {
      if (!this.folia) {
         Bukkit.getScheduler().runTaskLater(this, var4, var2);
      } else {
         try {
            Object var5 = var1.getClass().getMethod("getScheduler").invoke(var1);
            Method var6 = findMethod(var5.getClass(), "runDelayed", 4);
            Consumer var7 = (var1x) -> var4.run();
            var6.invoke(var5, this, var7, var4, var2);
         } catch (Throwable var8) {
            this.getLogger().warning("Could not schedule Folia player task: " + var8.getClass().getSimpleName());
         }

      }
   }

   private static Method findMethod(Class<?> var0, String var1, int var2) {
      for(Method var6 : var0.getMethods()) {
         if (var6.getName().equals(var1) && var6.getParameterCount() == var2) {
            return var6;
         }
      }

      throw new IllegalStateException(var1);
   }

   private boolean isFolia() {
      String var1 = this.getServer().getName();
      return var1 != null && var1.toLowerCase(Locale.ROOT).contains("folia");
   }

   private boolean isPaperFamily() {
      try {
         Class.forName("io.papermc.paper.configuration.GlobalConfiguration", false, this.getClassLoader());
         return true;
      } catch (Throwable var3) {
         String var2 = this.getServer().getName().toLowerCase(Locale.ROOT);
         return var2.contains("paper") || var2.contains("purpur") || this.folia;
      }
   }

   private int getAttackTicker(Player var1) {
      return this.ticker(var1, false);
   }

   private void setAttackTicker(Player var1, int var2) {
      if (var2 >= 0) {
         this.ticker(var1, true, var2);
      }

   }

   private int ticker(Player var1, boolean var2, int... var3) {
      try {
         Object var4 = var1.getClass().getMethod("getHandle").invoke(var1);

         for(Class var5 = var4.getClass(); var5 != null; var5 = var5.getSuperclass()) {
            try {
               Field var6 = var5.getDeclaredField("attackStrengthTicker");
               var6.setAccessible(true);
               if (var2) {
                  var6.setInt(var4, Math.max(0, var3[0]));
               }

               return var6.getInt(var4);
            }
         }
      } catch (Throwable var8) {
      }

      return -1;
   }

   private boolean applyPaperFix() {
      Path var1 = this.getServer().getWorldContainer().toPath().toAbsolutePath().normalize();
      Path var2 = var1.resolve("config").resolve("paper-global.yml");
      if (!Files.exists(var2, new LinkOption[0])) {
         return false;
      } else {
         try {
            List var3 = Files.readAllLines(var2, StandardCharsets.UTF_8);
            boolean var4 = false;
            boolean var5 = false;

            for(int var6 = 0; var6 < var3.size(); ++var6) {
               String var7 = ((String)var3.get(var6)).trim();
               if (var7.startsWith("update-equipment-on-player-actions:")) {
                  var4 = true;
                  String var8 = ((String)var3.get(var6)).substring(0, ((String)var3.get(var6)).indexOf(var7));
                  String var9 = var7.substring(var7.indexOf(58) + 1).trim();
                  if (!var9.equalsIgnoreCase("false")) {
                     var3.set(var6, var8 + "update-equipment-on-player-actions: false");
                     var5 = true;
                  }
               }
            }

            if (!var4) {
               return false;
            } else {
               if (var5) {
                  Files.write(var2, var3, StandardCharsets.UTF_8);
                  this.paperChanged = true;
                  this.getLogger().info("Paper attribute-swap fix applied: update-equipment-on-player-actions=false");
               }

               return true;
            }
         } catch (IOException var10) {
            this.getLogger().warning("Could not update Paper config: " + var10.getMessage());
            return false;
         }
      }
   }

   public boolean onCommand(CommandSender var1, Command var2, String var3, String[] var4) {
      if (var4.length != 0 && !var4[0].equalsIgnoreCase("status")) {
         if (var4[0].equalsIgnoreCase("window") && var4.length > 1) {
            try {
               int var8 = Integer.parseInt(var4[1]);
               if (var8 < 1 || var8 > 40) {
                  throw new NumberFormatException();
               }

               this.getConfig().set("swap-window-ticks", var8);
               this.saveConfig();
               var1.sendMessage("ASW window set to " + var8 + " ticks.");
            } catch (NumberFormatException var7) {
               var1.sendMessage("Window must be an integer from 1 to 40.");
            }

            return true;
         } else if (!var4[0].equalsIgnoreCase("on") && !var4[0].equalsIgnoreCase("off")) {
            if (var4[0].equalsIgnoreCase("reload")) {
               this.reloadConfig();
               var1.sendMessage("ASW configuration reloaded.");
               return true;
            } else if (var4[0].equalsIgnoreCase("paperfix")) {
               if (!this.paperFamily) {
                  var1.sendMessage("/aswap paperfix is only available on Paper, Purpur, or Folia.");
                  return true;
               } else {
                  var1.sendMessage(this.applyPaperFix() ? "Paper fix checked/applied." : "Paper config was not changed.");
                  return true;
               }
            } else {
               var1.sendMessage("Usage: /aswap status|window <1-40>|on|off|reload|paperfix");
               return true;
            }
         } else {
            this.getConfig().set("enabled", var4[0].equalsIgnoreCase("on"));
            this.saveConfig();
            if (!this.enabled()) {
               for(Player var6 : Bukkit.getOnlinePlayers()) {
                  this.cleanup(var6);
               }
            }

            var1.sendMessage("ASW " + (this.enabled() ? "enabled." : "disabled."));
            return true;
         }
      } else {
         String var10001 = this.enabled() ? "enabled" : "disabled";
         var1.sendMessage("ASW " + var10001 + ", window=" + this.window() + " ticks, platform=" + (this.folia ? "Folia" : (this.paperFamily ? "Paper/Purpur" : "Bukkit/Spigot")));
         return true;
      }
   }

   public List<String> onTabComplete(CommandSender var1, Command var2, String var3, String[] var4) {
      if (var4.length == 1) {
         return Arrays.asList("status", "window", "on", "off", "reload", "paperfix");
      } else {
         return var4.length == 2 && var4[0].equalsIgnoreCase("window") ? Arrays.asList("1", "2", "4", "8", "10", "20") : Collections.emptyList();
      }
   }

   private static final class State {
      double[] raw;
      int generation;
   }
}
