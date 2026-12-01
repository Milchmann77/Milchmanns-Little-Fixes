package net.milchmann77.milifi;

import java.lang.reflect.Field;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.registries.GameData;

public class Milchmann77Sounds
{
  public static final SoundEvent DOG_FARTING = newEvent("dog_farting");
  public static final SoundEvent VOMITING = newEvent("vomiting");
  public static final SoundEvent KNOCKING = newEvent("knocking");
  public static final SoundEvent PULSE = newEvent("pulse");
  public static final SoundEvent TOILET_FLUSH = newEvent("toilet_flush");
  // Laufen in Schleife, solange es laeuft - siehe NeedsHandler und client/NeedsSounds.
  public static final SoundEvent PEEING = newEvent("peeing");
  public static final SoundEvent POOPING = newEvent("pooping");
  // Geigerzaehler, drei Schleifen von langsam bis schnell - die Dateien kommen aus IC2,
  // siehe client/Ic2SoundPack und client/GeigerClient.
  public static final SoundEvent GEIGER_LOW = newEvent("geiger_low");
  public static final SoundEvent GEIGER_MED = newEvent("geiger_med");
  public static final SoundEvent GEIGER_HIGH = newEvent("geiger_high");
  
  private static SoundEvent newEvent(String name) { return (SoundEvent)(new SoundEvent(new ResourceLocation("milifi", name))).setRegistryName(new ResourceLocation("milifi", name)); }

  
  public static void register() {
    for (Field field : Milchmann77Sounds.class.getFields()) {
      if (field.getType() == SoundEvent.class)
        try {
          SoundEvent event = (SoundEvent)field.get(null);
          GameData.register_impl(event);
        } catch (IllegalAccessException e) {
          e.printStackTrace();
        }  
    } 
  }
}