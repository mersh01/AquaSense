package com.aquasense.authorization.domain;

public final class RoleAccessScope {

    public static final String TENANT = "TENANT";
    public static final String ORGANIZATION_UNIT = "ORGANIZATION_UNIT";
    public static final String SUBTREE = "SUBTREE";
    public static final String SELF = "SELF";
    public static final String ASSIGNED_RESOURCE = "ASSIGNED_RESOURCE";

    private RoleAccessScope() {
    }
}