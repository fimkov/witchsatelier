package com.fimkov.witchsatelier.platform.event;

/** An event a listener can call off; those after it do not hear of it then. */
public abstract class CancellableEvent {
    private boolean canceled;

    public boolean isCanceled() { return canceled; }

    public void setCanceled(boolean canceled) { this.canceled = canceled; }
}
