package com.example.etl.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "incident_reports")
public class IncidentReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String orderCode;

    @Column(nullable = false)
    private String licensePlate;

    private String incidentType;

    @Column(nullable = false)
    private String urgency;

    private LocalDateTime createdAt;

    public IncidentReport() {
        this.createdAt = LocalDateTime.now();
    }

    public void setOrderCode(String orderCode) { this.orderCode = orderCode; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }
    public void setIncidentType(String incidentType) { this.incidentType = incidentType; }
    public void setUrgency(String urgency) { this.urgency = urgency; }

    public Long getId() { return id; }
}
