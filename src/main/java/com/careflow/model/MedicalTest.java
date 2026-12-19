package com.careflow.model;

import com.careflow.model.enums.TestStatus;

/** One diagnostic test request and optional text result attached to a consultation. */
public class MedicalTest {

    private int id;
    private int consultationId;
    private String testName;
    private TestStatus status;
    private String result;

    public MedicalTest() {
        this.status = TestStatus.REQUESTED;
    }

    public MedicalTest(int id, int consultationId, String testName,
                       TestStatus status, String result) {
        this.id = id;
        this.consultationId = consultationId;
        this.testName = testName;
        this.status = status == null ? TestStatus.REQUESTED : status;
        this.result = result;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getConsultationId() {
        return consultationId;
    }

    public void setConsultationId(int consultationId) {
        this.consultationId = consultationId;
    }

    public String getTestName() {
        return testName;
    }

    public void setTestName(String testName) {
        this.testName = testName;
    }

    public TestStatus getStatus() {
        return status;
    }

    public void setStatus(TestStatus status) {
        this.status = status;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }
}
