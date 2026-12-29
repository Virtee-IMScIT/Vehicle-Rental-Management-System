package com.vrms.model;

public class Booking {
    private int    bookingId;
    private int    customerId;
    private String vehicleId;
    private String fromDate;
    private String toDate;
    private int    numDays;
    private double baseRent;          // rent before pricing rules
    private double weekendSurcharge;  // +₹200 per weekend day
    private double longRentalDiscount;// 10% off if days > 5
    private double totalRent;
    private double advancePaid;
    private double balanceDue;
    private double lateFine;          // extra days × penalty rate
    private int    extraDays;         // days returned late
    private String status;
    private String bookingDate;
    private String actualReturnDate;
    private int    bookedBy;
    private String notes;
    private double paidTotal;        // sum of VERIFIED payments
    private double declaredTotal;    // sum of all recorded payments (verified + pending verification)
    private String pickupAt;         // set when staff confirm vehicle hand-over

    // Joined fields
    private String customerName;
    private String vehicleName;
    private String vehicleType;
    private String bookedByName;

    public Booking() {}

    // ── Getters & Setters ──────────────────────────────────
    public int    getBookingId()           { return bookingId; }
    public void   setBookingId(int v)      { this.bookingId = v; }
    public int    getCustomerId()          { return customerId; }
    public void   setCustomerId(int v)     { this.customerId = v; }
    public String getVehicleId()           { return vehicleId; }
    public void   setVehicleId(String v)   { this.vehicleId = v; }
    public String getFromDate()            { return fromDate; }
    public void   setFromDate(String v)    { this.fromDate = v; }
    public String getToDate()              { return toDate; }
    public void   setToDate(String v)      { this.toDate = v; }
    public int    getNumDays()             { return numDays; }
    public void   setNumDays(int v)        { this.numDays = v; }
    public double getBaseRent()            { return baseRent; }
    public void   setBaseRent(double v)    { this.baseRent = v; }
    public double getWeekendSurcharge()    { return weekendSurcharge; }
    public void   setWeekendSurcharge(double v){ this.weekendSurcharge = v; }
    public double getLongRentalDiscount()  { return longRentalDiscount; }
    public void   setLongRentalDiscount(double v){ this.longRentalDiscount = v; }
    public double getTotalRent()           { return totalRent; }
    public void   setTotalRent(double v)   { this.totalRent = v; }
    public double getAdvancePaid()         { return advancePaid; }
    public void   setAdvancePaid(double v) { this.advancePaid = v; }
    public double getBalanceDue()          { return balanceDue; }
    public void   setBalanceDue(double v)  { this.balanceDue = v; }
    public double getLateFine()            { return lateFine; }
    public void   setLateFine(double v)    { this.lateFine = v; }
    public int    getExtraDays()           { return extraDays; }
    public void   setExtraDays(int v)      { this.extraDays = v; }
    public String getStatus()              { return status; }
    public void   setStatus(String v)      { this.status = v; }
    public String getBookingDate()         { return bookingDate; }
    public void   setBookingDate(String v) { this.bookingDate = v; }
    public String getActualReturnDate()    { return actualReturnDate; }
    public void   setActualReturnDate(String v){ this.actualReturnDate = v; }
    public int    getBookedBy()            { return bookedBy; }
    public void   setBookedBy(int v)       { this.bookedBy = v; }
    public String getNotes()               { return notes; }
    public void   setNotes(String v)       { this.notes = v; }
    public String getCustomerName()        { return customerName; }
    public void   setCustomerName(String v){ this.customerName = v; }
    public String getVehicleName()         { return vehicleName; }
    public void   setVehicleName(String v) { this.vehicleName = v; }
    public String getVehicleType()         { return vehicleType; }
    public void   setVehicleType(String v) { this.vehicleType = v; }
    public String getBookedByName()        { return bookedByName; }
    public void   setBookedByName(String v){ this.bookedByName = v; }
    public double getPaidTotal()           { return paidTotal; }
    public void   setPaidTotal(double v)   { this.paidTotal = v; }
    public double getDeclaredTotal()       { return declaredTotal; }
    public void   setDeclaredTotal(double v){ this.declaredTotal = v; }
    public String getPickupAt()            { return pickupAt; }
    public void   setPickupAt(String v)    { this.pickupAt = v; }
    /** Grand total payable = rent + late fine. */
    public double getGrandTotal()          { return totalRent + lateFine; }
}
