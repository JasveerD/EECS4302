package model.logical;

public class BinaryLogical extends LogicalOperation {
    public String operator;

    public BinaryLogical(LogicalOperation left, LogicalOperation right) {
        super(left, right);
    }
}
