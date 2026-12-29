package com.vrms.model;

public class MaintenanceLog {
    private int    logId;
    private String vehicleId;
    private String vehicleName;
    private String maintenanceType;
    private String description;
    private double cost;
    private String startDate;
    private String endDate;
    private String expectedEndDate;
    private String technician;
    private String status;
    private String loggedBy;     // stores staff/admin full name as String
    private String loggedAt;

    public MaintenanceLog() {}

    public int    getLogId()              { return logId; }
    public void   setLogId(int v)         { this.logId = v; }
    public String getVehicleId()          { return vehicleId; }
    public void   setVehicleId(String v)  { this.vehicleId = v; }
    public String getVehicleName()        { return vehicleName; }
    public void   setVehicleName(String v){ this.vehicleName = v; }
    public String getMaintenanceType()    { return maintenanceType; }
    public void   setMaintenanceType(String v){ this.maintenanceType = v; }
    public String getDescription()        { return description; }
    public void   setDescription(String v){ this.description = v; }
    public double getCost()               { return cost; }
    public void   setCost(double v)       { this.cost = v; }
    public String getStartDate()          { return startDate; }
    public void   setStartDate(String v)  { this.startDate = v; }
    public String getEndDate()            { return endDate; }
    public void   setEndDate(String v)    { this.endDate = v; }
    public String getTechnician()         { return technician; }
    public void   setTechnician(String v) { this.technician = v; }
    public String getStatus()             { return status; }
    public void   setStatus(String v)     { this.status = v; }
    public String getLoggedBy()           { return loggedBy; }
    public void   setLoggedBy(String v)   { this.loggedBy = v; }
    public String getLoggedAt()           { return loggedAt; }
    public void   setLoggedAt(String v)   { this.loggedAt = v; }

    public String getExpectedEndDate() { return expectedEndDate; }
    public void setExpectedEndDate(String expectedEndDate) { this.expectedEndDate = expectedEndDate; }
}
