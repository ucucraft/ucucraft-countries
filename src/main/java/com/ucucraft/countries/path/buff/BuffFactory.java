package com.ucucraft.countries.path.buff;

import com.ucucraft.countries.config.ConfigText;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.potion.PotionEffectType;

import com.ucucraft.countries.config.Sections;

/** Turns a paths.yml effect entry into a {@link PathBuff}. */
public final class BuffFactory {

    private final Logger logger;

    public BuffFactory(Logger logger) {
        this.logger = logger;
    }

    public PathBuff create(ConfigurationSection section) {
        String type = section.getString("type", "").toLowerCase();
        BuffScope scope = BuffScope.parse(section, logger);
        return switch (type) {
            case "attribute" -> attribute(section, scope);
            case "potion" -> potion(section, scope);
            case "damage" -> damage(section, scope);
            case "drops" -> drops(section, scope);
            case "claim-limit" -> new ClaimBuff(section.getInt("flat", 0), section.getInt("per-member", 0));
            case "era-cost" -> new EraCostBuff(section.getDouble("multiplier", 1.0));
            case "nomad" -> new NomadBuff(section.getString("buildings-from", ""),
                    Math.max(0, section.getDouble("move-cooldown-hours", 72)));
            case "plunder" -> new PlunderBuff(Math.max(0, section.getDouble("per-raid", 0)),
                    Math.max(0, section.getDouble("per-battle", 0)), Math.clamp(section.getDouble("max", 0), 0, 0.9),
                    Math.max(0, section.getDouble("target-cooldown-hours", 72)));
            case "temper" -> new TemperBuff(Math.max(0, section.getDouble("degrees", 0)), scope);
            case "growth" -> new GrowthBuff(Math.max(0, Math.min(1, section.getDouble("kindred-chance", 0))));
            case "ability" -> ability(section, scope);
            case "intrusion-stealth" -> new StealthBuff(Math.max(0, section.getInt("delay-seconds", 0)), scope);
            case "on-kill" -> onKill(section, scope);
            case "perk" -> perk(section, scope);
            case "standing" -> new StandingBuff(section.getDouble("daily-bonus", 0),
                    Math.max(0, section.getDouble("loss-multiplier", 1.0)),
                    Math.max(0, section.getDouble("treaty-multiplier", 1.0)),
                    Math.max(0, section.getDouble("floor", 0)), Math.max(0, section.getInt("tier-bonus", 0)),
                    section.getBoolean("named-alerts", false), scope);
            case "raid-terms" -> new RaidTermsBuff(Math.max(0, section.getDouble("shield-multiplier", 1.0)),
                    section.getBoolean("enemies-only", false), Math.max(0, section.getDouble("war-notice-hours", 0)),
                    Math.max(0, section.getDouble("raider-loss-multiplier", 1.0)),
                    Math.max(0, section.getInt("offer-seconds", 0)), scope);
            case "battle-terms" -> new BattleTermsBuff(Math.max(0, section.getDouble("notice-multiplier", 1.0)),
                    Math.max(0, section.getDouble("cooldown-multiplier", 1.0)), scope);
            case "alliance" -> new AllianceBuff(section.getInt("chunks-per-ally", 0),
                    section.getDouble("era-cost-per-ally", 0), Math.max(0, section.getInt("max-allies", 0)),
                    section.getBoolean("share-buffs", false));
            default -> {
                logger.warning("Unknown buff type '" + type + "' in paths.yml or relics.yml");
                yield null;
            }
        };
    }

    private PathBuff attribute(ConfigurationSection section, BuffScope scope) {
        String name = section.getString("attribute", "");
        NamespacedKey key = key(name);
        Attribute attribute = key != null ? Registry.ATTRIBUTE.get(key) : null;
        if (attribute == null) {
            logger.warning("Unknown attribute '" + name + "' in paths.yml or relics.yml");
            return null;
        }
        Operation operation;
        try {
            operation = Operation.valueOf(section.getString("operation", "add_number").toUpperCase());
        } catch (IllegalArgumentException e) {
            logger.warning("Unknown attribute operation '" + section.getString("operation") + "' in paths.yml or relics.yml");
            return null;
        }
        return new AttributeBuff(attribute, section.getDouble("amount", 0), operation, scope);
    }

    private PathBuff potion(ConfigurationSection section, BuffScope scope) {
        PotionEffectType type = potionType(section.getString("potion", ""));
        return type == null ? null : new PotionBuff(type, section.getInt("amplifier", 0), scope);
    }

    private PathBuff damage(ConfigurationSection section, BuffScope scope) {
        DamageBuff.Direction direction = "dealt".equalsIgnoreCase(section.getString("direction", "taken"))
                ? DamageBuff.Direction.DEALT : DamageBuff.Direction.TAKEN;
        Set<DamageCause> causes = EnumSet.noneOf(DamageCause.class);
        for (String name : section.getStringList("causes")) {
            try {
                causes.add(DamageCause.valueOf(name.trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                logger.warning("Unknown damage cause '" + name + "' in paths.yml or relics.yml");
            }
        }
        return new DamageBuff(direction, section.getDouble("multiplier", 1.0), causes, scope);
    }

    private PathBuff drops(ConfigurationSection section, BuffScope scope) {
        Set<Material> materials = new LinkedHashSet<>();
        for (String name : section.getStringList("materials")) {
            Material material = Material.matchMaterial(name);
            if (material == null) {
                logger.warning("Unknown material '" + name + "' in paths.yml or relics.yml");
                continue;
            }
            materials.add(material);
        }
        return new DropBuff(section.getDouble("multiplier", 1.0), materials, scope);
    }

    private PathBuff onKill(ConfigurationSection section, BuffScope scope) {
        PotionEffectType type = potionType(section.getString("potion", ""));
        if (type == null) {
            return null;
        }
        OnKillBuff.Victims victims;
        try {
            victims = OnKillBuff.Victims.valueOf(section.getString("victims", "hostile").toUpperCase());
        } catch (IllegalArgumentException e) {
            logger.warning("Unknown on-kill victims '" + section.getString("victims") + "' in paths.yml or relics.yml");
            return null;
        }
        return new OnKillBuff(type, section.getInt("amplifier", 0), Math.max(1, section.getInt("seconds", 5)),
                victims, scope);
    }

    private PathBuff perk(ConfigurationSection section, BuffScope scope) {
        PerkBuff.Perk perk = PerkBuff.Perk.of(section.getString("perk", ""));
        if (perk == null) {
            logger.warning("Unknown perk '" + section.getString("perk") + "' in paths.yml or relics.yml");
            return null;
        }
        PotionEffectType potion = perk.needsPotion() ? potionType(section.getString("potion", "")) : null;
        if (perk.needsPotion() && potion == null) {
            return null;
        }
        PerkBuff.Victims victims = "animals".equalsIgnoreCase(section.getString("victims", "hostile"))
                ? PerkBuff.Victims.ANIMALS : PerkBuff.Victims.HOSTILE;
        return new PerkBuff(perk, Math.clamp(section.getDouble("chance", 1), 0, 1), Math.max(0, section.getDouble("value", 0)),
                Math.max(0, section.getInt("limit", 0)), Math.max(1, section.getInt("seconds", 5)),
                potion, Math.max(0, section.getInt("amplifier", 0)), victims, scope);
    }

    private PathBuff ability(ConfigurationSection section, BuffScope scope) {
        String id = section.getString("id");
        if (id == null) {
            logger.warning("Ability without an 'id' in paths.yml or relics.yml");
            return null;
        }
        AbilityBuff.Target target;
        try {
            target = AbilityBuff.Target.valueOf(section.getString("target", "self").toUpperCase());
        } catch (IllegalArgumentException e) {
            logger.warning("Unknown ability target '" + section.getString("target") + "' in paths.yml or relics.yml");
            return null;
        }
        List<AbilityBuff.TimedPotion> effects = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("effects")) {
            ConfigurationSection child = Sections.of(raw);
            PotionEffectType type = potionType(child.getString("potion", ""));
            if (type != null) {
                effects.add(new AbilityBuff.TimedPotion(type,
                        child.getInt("amplifier", 0), child.getInt("seconds", 30)));
            }
        }
        return new AbilityBuff(id.toLowerCase(), ConfigText.display("ability." + id.toLowerCase(), section.getString("display", id)), target,
                section.getDouble("radius", 16), section.getLong("cooldown-seconds", 0),
                section.getBoolean("broadcast", false), effects, scope,
                section.getBoolean("include-allies", false), Math.max(0, section.getDouble("shield-hours", 0)),
                Math.max(0, section.getDouble("restore-rating", 0)));
    }

    private PotionEffectType potionType(String name) {
        NamespacedKey key = key(name);
        PotionEffectType type = key != null ? Registry.POTION_EFFECT_TYPE.get(key) : null;
        if (type == null) {
            logger.warning("Unknown potion effect '" + name + "' in paths.yml or relics.yml");
        }
        return type;
    }

    /** Null for names that are not a valid key at all, so the caller can report them. */
    private NamespacedKey key(String name) {
        try {
            return NamespacedKey.minecraft(name.trim().toLowerCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
