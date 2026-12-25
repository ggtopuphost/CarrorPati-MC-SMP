package com.carorpati.smp.model;

public enum BusinessRank {
    TRAINEE(false, false, false, false),
    CLERK(true, false, false, false),
    SUPERVISOR(true, true, false, false),
    MANAGER(true, true, true, true);

    private final boolean canRestock;
    private final boolean canSetPrice;
    private final boolean canManageStaff;
    private final boolean canWithdraw;

    BusinessRank(boolean canRestock, boolean canSetPrice, boolean canManageStaff, boolean canWithdraw) {
        this.canRestock = canRestock;
        this.canSetPrice = canSetPrice;
        this.canManageStaff = canManageStaff;
        this.canWithdraw = canWithdraw;
    }

    public boolean canRestock() { return canRestock; }
    public boolean canSetPrice() { return canSetPrice; }
    public boolean canManageStaff() { return canManageStaff; }
    public boolean canWithdraw() { return canWithdraw; }
}
