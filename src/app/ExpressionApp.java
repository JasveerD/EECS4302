package app;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.tree.ParseTree;

import antlr.ExprLexer;
import antlr.ExprParser;
import model.*;
import output.HtmlGenerator;


public class ExpressionApp {

	public static void main(String[] args) {
		if (args.length != 1) {
			System.err.print("one input file required");
		} else {
			String fileName = args[0];
			String outputPath = fileName.replaceAll("input_(\\d+)\\.txt$", "output_$1.html");
			MyErrorListener errorListener = new MyErrorListener();
			ExprParser parser = getParser(fileName, errorListener);
			ParseTree AST = parser.prog();

			if (errorListener.hasError()) {
				// Syntax error: still generate an HTML report with the syntax error info
				HtmlGenerator gen = new HtmlGenerator(fileName, errorListener.errors,
					new ArrayList<>(), new HashMap<>());
				gen.generate(outputPath);
				System.out.println("Output written to " + outputPath);
			} else {
				AntlrToProgram progVisitor = new AntlrToProgram();
				Program prog = progVisitor.visit(AST);

				HtmlGenerator gen = new HtmlGenerator(fileName, progVisitor.semanticErrors,
					prog.varsInOrder, progVisitor.varTypes);
				gen.generate(outputPath);
				System.out.println("Output written to " + outputPath);
			}
		}
	}

	private static ExprParser getParser(String fileName, MyErrorListener errorListener) {
		ExprParser parser = null;

		try {
			CharStream input = CharStreams.fromFileName(fileName);
			ExprLexer lexer = new ExprLexer(input);
			lexer.removeErrorListeners();
			lexer.addErrorListener(errorListener);
			CommonTokenStream tokens = new CommonTokenStream(lexer);
			parser = new ExprParser(tokens);

			parser.removeErrorListeners();
			parser.addErrorListener(errorListener);
		} catch (IOException e) {
			e.printStackTrace();
		}
		return parser;
	}

}
