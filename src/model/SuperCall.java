package model;

public class SuperCall extends Expression {
    public String parentType;

    public SuperCall(String parentType) {
        this.parentType = parentType;
    }
}
