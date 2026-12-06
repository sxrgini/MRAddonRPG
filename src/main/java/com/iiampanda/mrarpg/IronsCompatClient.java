package com.iiampanda.mrarpg;

import com.iiampanda.morph.client.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public final class IronsCompatClient
{
    private IronsCompatClient()
    {
    }

    public static double max()
    {
        Player p = Minecraft.getInstance().player;
        return p == null ? 0D : IronsCompat.maxOf(p);
    }

    public static void tick(Player player)
    {
        if(IronsCompat.active && player == Minecraft.getInstance().player)
        {
            ClientState.DATA.biomass = IronsCompat.clientManaValue(player);
        }
    }
}
