package model;

public class Cast extends Expression {
    String id;
    String type;

    public Cast(String id, String type) {
        this.id = id;
        this.type = type;
    }
}
