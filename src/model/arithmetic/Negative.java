package model.arithmetic;

public class Negative extends ArithmeticOperation {
    public ArithmeticOperation value;

    public Negative(ArithmeticOperation value) {
        this.value = value;
    }
}
