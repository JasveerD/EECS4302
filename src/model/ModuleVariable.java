package model;

public class ModuleVariable extends Expression {
    public String id;
    public String type;

    public ModuleVariable(String id, String type) {
        this.id = id;
        this.type = type;
    }
}
