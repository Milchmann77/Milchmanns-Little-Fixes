package net.milchmann77.milifi.element;

/**
 * Anzeigenamen. Die Sprachdateien haben je Element einen Namen
 * (milifi.element.scandium=Scandium) und je Form ein Muster
 * (milifi.element.form.ingot=%sbarren, auf Englisch "%s Ingot").
 */
@SuppressWarnings("deprecation")
public final class ElementNames {

    private ElementNames() {
    }

    public static String nameKey(Element e) {
        return "milifi.element." + e.key();
    }

    public static String formKey(ElementForm form) {
        return "milifi.element.form." + form.prefix;
    }

    /** "Scandiumbarren" - auf Server und Client, wie Item.getItemStackDisplayName. */
    public static String display(Element e, ElementForm form) {
        String name = net.minecraft.util.text.translation.I18n.translateToLocal(nameKey(e));
        return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(formKey(form), name).trim();
    }
}
