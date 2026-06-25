package com.aeronuk.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class Passenger {

    @Column(name = "passenger_first_name", nullable = false)
    private String firstName;

    @Column(name = "passenger_last_name", nullable = false)
    private String lastName;

    @Column(name = "passenger_email", nullable = false)
    private String email;

    @Column(name = "passenger_phone")
    private String phone;

    protected Passenger() {}

    public Passenger(String firstName, String lastName, String email, String phone) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
    }

    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
}
