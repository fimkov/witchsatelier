package com.fimkov.witchsatelier.platform.event;

public final class ComputeFovModifierEvent {
    private float newFovModifier;

    public ComputeFovModifierEvent(float newFovModifier) {
        this.newFovModifier = newFovModifier;
    }

    public float getNewFovModifier() { return newFovModifier; }

    public void setNewFovModifier(float newFovModifier) { this.newFovModifier = newFovModifier; }
}
