package com.gymmanagement.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "roles")
class Role {

    @Id
    private Long id;

    @Column(nullable = false, length = 20)
    private String code;

    protected Role() {}

    String code() {
        return code;
    }
}
