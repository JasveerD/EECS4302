package model;

import antlr.ExprBaseVisitor;
import antlr.ExprParser;
import antlr.ExprParser.*;

import java.util.*;
import org.antlr.v4.runtime.tree.ParseTree;

public class AntlrToProgram extends ExprBaseVisitor<Program> {

    public List<String> semanticErrors; // to be accessed by the main application program
    public List<String> vars;
    public Map<String, String> varTypes; // variable name -> type, exposed for HTML output

    @Override
    public Program visitProgram(ExprParser.ProgramContext ctx) {
        Program prog = new Program();

        semanticErrors = new ArrayList<>();
        // a helper visitor for transforming each subtree into an Expression object
        AntlrToExpression exprVisitor = new AntlrToExpression(semanticErrors);
        for (int i = 0; i < ctx.getChildCount(); i++) {
            if (i == ctx.getChildCount() - 1) {
                // last child the start symbol prog is EOF
                // Do not visit this child and attempt to convert it to an Expression object
            } else {
                ParseTree child = ctx.getChild(i);
                if (child instanceof Module_declarationContext || child instanceof Function_declarationContext || child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                    prog.expressions.add(exprVisitor.visit(ctx.getChild(i)));
                }
            }
        }

        // expose vars and varTypes so the main app can pass it to the HTML generator
        this.vars = exprVisitor.vars;
        this.varTypes = exprVisitor.varTypes;

        return prog;
    }
}
