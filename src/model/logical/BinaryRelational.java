package model.logical;

import model.arithmetic.ArithmeticOperation;

public class BinaryRelational extends LogicalOperation {
    public ArithmeticOperation left;
    public ArithmeticOperation right;
    public String operator;

    public BinaryRelational(ArithmeticOperation left, ArithmeticOperation right) {
        this.left = left;
        this.right = right;
    }
}
