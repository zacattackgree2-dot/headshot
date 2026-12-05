package com.example.headshot;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Mod(HeadshotMod.MOD_ID)
public class HeadshotMod {
    public static final String MOD_ID = "headshot";

    // Top fraction of the hitbox that counts as the head (0.25 = top 25%)
    private static final double HEAD_FRACTION = 0.25;

    // Extra damage a headshot deals, ignoring armor. 40 = 20 hearts (kills zombies,
    // skeletons, creepers, players). Iron golems (100) take 3 shots, wardens (500) take 13.
    private static final float HEADSHOT_DAMAGE = 40f;

    // Targets that took a headshot this tick -> game time of the hit
    private final Map<UUID, Long> headshotTargets = new HashMap<>();

    public HeadshotMod() {
        NeoForge.EVENT_BUS.register(this);
    }

    // Step 1: detect the headshot, but leave the damage alone so blood mods see a normal hit
    @SubscribeEvent
    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;

        Entity direct = event.getSource().getDirectEntity();
        Entity attacker = event.getSource().getEntity();
        if (attacker == null) return;

        Double hitY = null;
        AABB box = target.getBoundingBox().inflate(0.15);

        if (direct != null && direct != attacker) {
            // Bullets, arrows, thrown things: use where that entity is
            hitY = direct.getY();
        } else if (attacker instanceof LivingEntity shooter) {
            // Melee and hitscan guns: ray from the attacker's eyes along their crosshair
            Vec3 from = shooter.getEyePosition();
            Vec3 to = from.add(shooter.getLookAngle().scale(128.0));
            Optional<Vec3> hit = box.clip(from, to);
            if (hit.isPresent()) hitY = hit.get().y;
        }

        if (hitY == null) return;

        double headStart = target.getBoundingBox().maxY - target.getBbHeight() * HEAD_FRACTION;
        if (hitY >= headStart) {
            headshotTargets.put(target.getUUID(), target.level().getGameTime());
        }
    }

    // Step 2: after the normal hit lands, take away the extra headshot damage
    @SubscribeEvent
    public void onDamageApplied(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;

        Long time = headshotTargets.remove(target.getUUID());
        if (time == null) return;
        if (time != target.level().getGameTime()) return; // stale entry, ignore

        if (target.isAlive() && !target.isDeadOrDying()) {
            DamageSource source = event.getSource();
            float newHealth = target.getHealth() - HEADSHOT_DAMAGE;
            if (newHealth <= 0f) {
                target.setHealth(0f);
                target.die(source);
            } else {
                target.setHealth(newHealth);
            }
        }
    }
}
