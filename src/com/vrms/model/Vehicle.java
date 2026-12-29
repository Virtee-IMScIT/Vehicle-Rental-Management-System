package com.vrms.model;

public class Vehicle {
    private String vehicleId;
    private String vehicleName;
    private String vehicleType;
    private String brand;
    private String model;
    private int year;
    private String color;
    private double rentPerDay;
    private String availability;
    private String fuelType;
    private int seats;
    private String description;
    private String addedDate;

    public Vehicle() {}

    public Vehicle(String vehicleId, String vehicleName, String vehicleType, String brand,
                   String model, int year, String color, double rentPerDay,
                   String availability, String fuelType, int seats, String description) {
        this.vehicleId = vehicleId;
        this.vehicleName = vehicleName;
        this.vehicleType = vehicleType;
        this.brand = brand;
        this.model = model;
        this.year = year;
        this.color = color;
        this.rentPerDay = rentPerDay;
        this.availability = availability;
        this.fuelType = fuelType;
        this.seats = seats;
        this.description = description;
    }

    public String getVehicleId() { return vehicleId; }
    public void setVehicleId(String vehicleId) { this.vehicleId = vehicleId; }

    public String getVehicleName() { return vehicleName; }
    public void setVehicleName(String vehicleName) { this.vehicleName = vehicleName; }

    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }

    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public double getRentPerDay() { return rentPerDay; }
    public void setRentPerDay(double rentPerDay) { this.rentPerDay = rentPerDay; }

    public String getAvailability() { return availability; }
    public void setAvailability(String availability) { this.availability = availability; }

    public String getFuelType() { return fuelType; }
    public void setFuelType(String fuelType) { this.fuelType = fuelType; }

    public int getSeats() { return seats; }
    public void setSeats(int seats) { this.seats = seats; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getAddedDate() { return addedDate; }
    public void setAddedDate(String addedDate) { this.addedDate = addedDate; }

    @Override
    public String toString() {
        return vehicleId + " - " + vehicleName + " (" + vehicleType + ") ₹" + rentPerDay + "/day";
    }
}
