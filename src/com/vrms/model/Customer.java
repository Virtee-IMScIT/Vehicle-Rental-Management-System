package com.vrms.model;

public class Customer {
    private int customerId;
    private String fullName;
    private String email;
    private String phone;
    private String address;
    private String licenseNo;
    private String idProofType;
    private String idProofNo;
    private String registeredDate;
    private boolean active;
    private int userId;

    public Customer() {}

    public Customer(String fullName, String email, String phone, String address,
                    String licenseNo, String idProofType, String idProofNo) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.address = address;
        this.licenseNo = licenseNo;
        this.idProofType = idProofType;
        this.idProofNo = idProofNo;
    }

    public int getCustomerId() { return customerId; }
    public void setCustomerId(int customerId) { this.customerId = customerId; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getLicenseNo() { return licenseNo; }
    public void setLicenseNo(String licenseNo) { this.licenseNo = licenseNo; }

    public String getIdProofType() { return idProofType; }
    public void setIdProofType(String idProofType) { this.idProofType = idProofType; }

    public String getIdProofNo() { return idProofNo; }
    public void setIdProofNo(String idProofNo) { this.idProofNo = idProofNo; }

    public String getRegisteredDate() { return registeredDate; }
    public void setRegisteredDate(String registeredDate) { this.registeredDate = registeredDate; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    @Override
    public String toString() {
        return customerId + " - " + fullName + " | " + phone;
    }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }
}
