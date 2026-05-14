package com.example.species;

public class User {
    private int id;
    private String fullName;
    private String email;
    private String password;
    private String createdAt;
    private String role;

    public User() {
    }

    public User(int id, String fullName, String email, String password, String createdAt) {
        this(id, fullName, email, password, createdAt, UserRoles.USER);
    }

    public User(int id, String fullName, String email, String password, String createdAt, String role) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.password = password;
        this.createdAt = createdAt;
        this.role = UserRoles.normalize(role);
    }

    public User(String fullName, String email, String password) {
        this(fullName, email, password, UserRoles.USER);
    }

    public User(String fullName, String email, String password, String role) {
        this.fullName = fullName;
        this.email = email;
        this.password = password;
        this.role = UserRoles.normalize(role);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getRole() {
        return UserRoles.normalize(role);
    }

    public void setRole(String role) {
        this.role = UserRoles.normalize(role);
    }
}