package model;

import org.antlr.v4.runtime.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MyErrorListener extends BaseErrorListener {
	public List<String> errors = new ArrayList<>();

	@Override
	public void syntaxError(
			Recognizer<?, ?> recognizer,
			Object offendingSymbol,
			int line, int charPositionInLine,
			String msg,
			RecognitionException e) {

		List<String> stack = ((Parser) recognizer).getRuleInvocationStack();
		Collections.reverse(stack);
		errors.add( "Token " + "\"" + ((Token) offendingSymbol).getText() + "\""
							+
							" (line " + line + ", column " + (charPositionInLine + 1) + ")"
							+
							": " + msg);
	}

	public boolean hasError() {
		return !this.errors.isEmpty();
	}
}
