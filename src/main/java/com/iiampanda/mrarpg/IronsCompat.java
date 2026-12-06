package com.iiampanda.mrarpg;

import com.iiampanda.morph.api.AddonApi;
import com.iiampanda.morph.common.morph.MorphManager;
import com.iiampanda.morph.common.save.PlayerData;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Optional compatibility with Iron's Spells 'n Spellbooks: when it is installed, Morph's resource (Mana)
 * is the Iron's mana pool. Uses reflection only, so Iron's is never required.
 */
public final class IronsCompat
{
    public static boolean active;

    private static Method getMagicData;
    private static Method getMana;
    private static Method setMana;
    private static Method clientMana;
    private static Holder<Attribute> maxMana;

    private static final Map<PlayerData, Double> MAX = new WeakHashMap<>();
    private static final Map<UUID, Double> LAST = new HashMap<>();

    private IronsCompat()
    {
    }

    @SuppressWarnings("unchecked")
    public static void init()
    {
        try
        {
            Class<?> magic = Class.forName("io.redspace.ironsspellbooks.api.magic.MagicData");
            getMagicData = magic.getMethod("getPlayerMagicData", net.minecraft.world.entity.LivingEntity.class);
            getMana = magic.getMethod("getMana");
            setMana = magic.getMethod("setMana", float.class);
            Class<?> attrs = Class.forName("io.redspace.ironsspellbooks.api.registry.AttributeRegistry");
            Field f = attrs.getField("MAX_MANA");
            maxMana = (Holder<Attribute>)f.get(null);
            try
            {
                clientMana = Class.forName("io.redspace.ironsspellbooks.player.ClientMagicData").getMethod("getPlayerMana");
            }
            catch(ReflectiveOperationException e)
            {
                clientMana = null;
            }
            active = true;
            AddonApi.hideResourceBar = true;
            AddonApi.maxOverride = IronsCompat::max;
        }
        catch(ReflectiveOperationException | RuntimeException | LinkageError e)
        {
            active = false;
            System.err.println("[mrarpg] Iron's Spells 'n Spellbooks found but its mana API could not be used; using Morph's own Mana. " + e);
        }
    }

    private static double max(PlayerData data)
    {
        if(isClientData(data))
        {
            return IronsCompatClient.max();
        }
        synchronized(MAX)
        {
            Double d = MAX.get(data);
            return d == null ? 0D : d;
        }
    }

    private static boolean isClientData(PlayerData data)
    {
        try
        {
            return data == com.iiampanda.morph.client.ClientState.DATA;
        }
        catch(LinkageError e)
        {
            return false;
        }
    }

    public static double mana(Player player)
    {
        try
        {
            Object md = getMagicData.invoke(null, player);
            return ((Number)getMana.invoke(md)).doubleValue();
        }
        catch(ReflectiveOperationException e)
        {
            return 0D;
        }
    }

    public static double clientManaValue(Player player)
    {
        try
        {
            if(clientMana != null)
            {
                return ((Number)clientMana.invoke(null)).doubleValue();
            }
        }
        catch(ReflectiveOperationException e)
        {
            // fall through
        }
        return mana(player);
    }

    public static double maxOf(Player player)
    {
        return player.getAttributeValue(maxMana);
    }

    private static void set(Player player, double value)
    {
        try
        {
            Object md = getMagicData.invoke(null, player);
            setMana.invoke(md, (float)value);
        }
        catch(ReflectiveOperationException e)
        {
            // ignore
        }
    }

    public static void serverTick(ServerPlayer sp)
    {
        if(!active)
        {
            return;
        }
        PlayerData d = MorphManager.data(sp);
        if(!com.iiampanda.morph.common.biomass.Upgrades.has(d, com.iiampanda.morph.common.biomass.Upgrades.ID_MORPH_ABILITY))
        {
            // Iron's mana regenerates, so the "buy Morph Ability with mana" step makes no sense: grant it.
            d.purchased.put(com.iiampanda.morph.common.biomass.Upgrades.ID_MORPH_ABILITY, 1);
            MorphManager.sendData(sp);
        }
        double max = maxOf(sp);
        double m = mana(sp);
        Double last = LAST.get(sp.getUUID());
        if(last != null)
        {
            double delta = d.biomass - last;
            if(Math.abs(delta) > 1.0E-6D)
            {
                m = Math.max(0D, Math.min(max, m + delta));
                set(sp, m);
            }
        }
        d.biomass = m;
        LAST.put(sp.getUUID(), m);
        synchronized(MAX)
        {
            MAX.put(d, max);
        }
    }

    public static void forget(UUID id)
    {
        LAST.remove(id);
    }
}
