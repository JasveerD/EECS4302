package model.arithmetic;

public class BinaryArithmetic extends ArithmeticOperation {
    public String operator;

    public BinaryArithmetic(ArithmeticOperation left, ArithmeticOperation right) {
        super(left, right);
    }
}
