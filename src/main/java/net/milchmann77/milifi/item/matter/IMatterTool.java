package net.milchmann77.milifi.item.matter;

/**
 * Die neun Materie-Werkzeuge. Sie erben von verschiedenen Werkzeugklassen
 * aus ProjectE; der Werkzeugtyp steht deshalb hier.
 */
public interface IMatterTool extends IMatterItem {

    MatterToolType getToolType();

    @Override
    default String getModelName() {
        return "matter_" + getToolType().id();
    }
}
