package com.careflow.model;

/** Value object grouping a patient's vital signs recorded during a consultation. */
public class VitalSigns {

    private Integer systolic;
    private Integer diastolic;
    private Integer heartRate;
    private Double temperature;
    private Integer oxygen;

    public VitalSigns() {
    }

    public VitalSigns(Integer systolic, Integer diastolic, Integer heartRate,
                      Double temperature, Integer oxygen) {
        this.systolic = systolic;
        this.diastolic = diastolic;
        this.heartRate = heartRate;
        this.temperature = temperature;
        this.oxygen = oxygen;
    }

    public Integer getSystolic() {
        return systolic;
    }

    public void setSystolic(Integer systolic) {
        this.systolic = systolic;
    }

    public Integer getDiastolic() {
        return diastolic;
    }

    public void setDiastolic(Integer diastolic) {
        this.diastolic = diastolic;
    }

    public Integer getHeartRate() {
        return heartRate;
    }

    public void setHeartRate(Integer heartRate) {
        this.heartRate = heartRate;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public Integer getOxygen() {
        return oxygen;
    }

    public void setOxygen(Integer oxygen) {
        this.oxygen = oxygen;
    }
}
