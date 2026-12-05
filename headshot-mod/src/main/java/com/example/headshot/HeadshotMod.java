package com.example.headshot;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Optional;

@Mod(HeadshotMod.MOD_ID)
public class HeadshotMod {
    public static final String MOD_ID = "headshot";

    // Top fraction of the hitbox that counts as the head (0.25 = top 25%)
    private static final double HEAD_FRACTION = 0.25;

    // true = the shooter gets a chat message on every hit showing what the mod saw.
    // Useful for testing with Point Blank guns. Set to false when done.
    private static final boolean DEBUG = true;

    public HeadshotMod() {
        NeoForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;

        Entity direct = event.getSource().getDirectEntity();
        Entity attacker = event.getSource().getEntity();
        if (attacker == null) return;

        Double hitY = null;
        String method = "none";
        AABB box = target.getBoundingBox().inflate(0.15);

        if (direct != null && direct != attacker) {
            // Bullets, arrows, thrown things: use where that entity is
            hitY = direct.getY();
            method = "entity:" + direct.getType().builtInRegistryHolder().key().location();
        } else if (attacker instanceof LivingEntity shooter) {
            // Melee and hitscan guns: ray from the attacker's eyes along their crosshair
            Vec3 from = shooter.getEyePosition();
            Vec3 to = from.add(shooter.getLookAngle().scale(128.0));
            Optional<Vec3> hit = box.clip(from, to);
            if (hit.isPresent()) hitY = hit.get().y;
            method = "ray";
        }

        double headStart = target.getBoundingBox().maxY - target.getBbHeight() * HEAD_FRACTION;
        boolean headshot = hitY != null && hitY >= headStart;

        if (DEBUG && attacker instanceof ServerPlayer p) {
            p.sendSystemMessage(Component.literal(
                    "[headshot] " + event.getSource().type().msgId()
                            + " via " + method
                            + (hitY == null ? " (no hit pos)" : String.format(" y=%.2f head>=%.2f", hitY, headStart))
                            + (headshot ? " HEADSHOT" : "")));
        }

        if (headshot) {
            // Huge damage so armor and enchantments can't absorb it
            event.setAmount(1_000_000f);
        }
    }
}
