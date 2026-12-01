package net.milchmann77.milifi.element;

/**
 * Anzeigenamen. Die Sprachdateien haben je Element einen Namen
 * (milifi.element.scandium=Scandium) und je Form ein Muster
 * (milifi.element.form.ingot=%sbarren, auf Englisch "%s Ingot").
 *
 * Passt das Muster nicht - "Element 119barren" -, steht der ganze Name unter
 * milifi.element.form.<form>.<element> (milifi.element.form.ingot.ununennium=
 * Element-119-Barren) und geht vor.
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
        String whole = formKey(form) + "." + e.key();
        if (net.minecraft.util.text.translation.I18n.canTranslate(whole)) {
            return net.minecraft.util.text.translation.I18n.translateToLocal(whole).trim();
        }
        String name = net.minecraft.util.text.translation.I18n.translateToLocal(nameKey(e));
        return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(formKey(form), name).trim();
    }
}
