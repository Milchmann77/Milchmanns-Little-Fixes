package net.milchmann77.milifi.util;

/**
 * Eine TileEntity, aus der keine Strahlung herauskommt - was darin liegt,
 * zaehlt nicht als Quelle (RadiationSources.contents): kein Schaden in der
 * Naehe, kein Knacken, keine Funken des Geigerzaehlers. Die Blei- und die
 * Wolframtruhe (chest/TileEntityShieldedChest).
 */
public interface IRadiationShielded {
}
