package model.logical;

public class BooleanLiteral extends LogicalOperation {
    public boolean value;

    public BooleanLiteral(boolean value) {
        this.value = value;
    }
}
