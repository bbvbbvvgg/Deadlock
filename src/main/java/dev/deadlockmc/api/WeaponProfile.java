package dev.deadlockmc.api;
/** Gameplay units: damage per pellet, rounds/sec, reload sec, range in Minecraft blocks, spread degrees. */
public record WeaponProfile(String name,double damage,double roundsPerSecond,int magazine,double reloadSeconds,
    double range,int pellets,double spreadDegrees,double falloffStart,double minDamageFraction,double projectileSpeed,double headshotMultiplier) {
    public static final WeaponProfile DEFAULT=new WeaponProfile("Repeater",8,5,20,1.8,45,1,1.2,18,.5,70,1.5);
}
