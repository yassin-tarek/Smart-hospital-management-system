package com.careflow.model;

/** Read-only aggregate row for per-department appointments and revenue (in piasters). */
public record DepartmentBreakdown(String departmentName, int appointments, long revenue) {
}
