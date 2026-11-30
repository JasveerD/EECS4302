package model;

public class FunctionCall extends Expression {
    public String id;
    public String returnType;

    public FunctionCall(String id, String returnType) {
        this.id = id;
        this.returnType = returnType;
    }
}
