
import java.io.*;
import java.util.*;

public class Lex
{

    // structured Token object that the parser will consume
    public static class Token
    {
        public String type;   // e.g. KEYWORD, IDENTIFIER, INT_CONST, ARITH_OP, etc.
        public String value;  // the actual text from the source file
        public int    line;   // line number where the token was found
        public int    col;    // column position where the token starts

        public Token(String type, String value, int line, int col)
        {
            this.type  = type;
            this.value = value;
            this.line  = line;
            this.col   = col;
        }

        @Override
        public String toString()
        {
            return String.format("Line%d: Col%d %s %s", line, col, type, value);
        }
    }

    static boolean      inBlockComment = false;        // tracks whether we are inside a /* */ block comment across lines
    static List<String> lexErrors      = new ArrayList<>(); // collected lexical errors for the summary

    // collect a lexical error; printing is deferred to the token stream output section
    // so errors appear inside the correct output section, not before it
    static void recordError(String message)
    {
        lexErrors.add(message);
    }

    public static int lexErrorCount() { return lexErrors.size(); } // called by table_parser to include lex errors in the summary

    public static void main(String[] args) throws IOException
    {
        Scanner scanner = new Scanner(System.in); // prompt the user for a file path

        System.out.print("Enter the name of the file: ");
        String fileName = scanner.nextLine(); // read the path entered by the user

        List<Token> tokens = tokenizeFile(fileName); // lex the whole file

        System.out.println("\n--- Token Stream ---");
        for (Token t : tokens)
        {
            System.out.println(t); // prints in format: Line<L>: Col<C> <TYPE> <value>
        }
    }

    // public entry point: lex an entire file and return the ordered token stream
    // the parser calls this method to get its input
    public static List<Token> tokenizeFile(String fileName) throws IOException
    {
        List<Token> tokens = new ArrayList<>(); // accumulator for all tokens in the file
        inBlockComment = false;  // reset state for each new file
        lexErrors.clear();       // reset error list for each new file

        try (BufferedReader readerMane = new BufferedReader(new FileReader(fileName)))
        {
            String line;           // current line being scanned
            int NumOfLine = 1;     // line counter, 1-based to match source file line numbers

            while ((line = readerMane.readLine()) != null) // iterate over each line
            {
                processMane(line, NumOfLine, tokens); // tokenize the line
                NumOfLine++;                          // advance line counter
            }
        }

        return tokens;
    }

    // processes a single line, appending any tokens found to the shared token list
    private static void processMane(String line, int NumOfLine, List<Token> tokens)
    {
        int i = 0;                        // current character index in the line
        int LengthOfLine = line.length(); // cache length to avoid repeated calls

        while (i < LengthOfLine) // scan character by character until end of line
        {
            // if we are inside a block comment, look for the closing */
            if (inBlockComment)
            {
                int end = line.indexOf("*/", i); // search for closing block comment marker
                if (end == -1)
                {
                    return; // entire remaining line is inside the block comment
                }
                else
                {
                    inBlockComment = false; // found the closing */, exit block comment mode
                    i = end + 2;            // advance past the closing */
                    continue;
                }
            }

            char character = line.charAt(i);

            // skip whitespace
            if (character == ' ' || character == '\t')
            {
                i++;
                continue;
            }

            // check for single-line comment (//) or block comment (/*)
            if (character == '/' && i + 1 < LengthOfLine)
            {
                if (line.charAt(i + 1) == '/')
                {
                    return; // rest of line is a single-line comment, skip it
                }
                else if (line.charAt(i + 1) == '*')
                {
                    inBlockComment = true; // entering a block comment
                    i += 2;
                    continue;
                }
            }

            // STRING_CONST: text enclosed in double quotes
            if (character == '"')
            {
                int start = i + 1;                      // column of first character inside the quotes
                int end = line.indexOf('"', i + 1);     // find the closing double quote

                if (end == -1)
                {
                    recordError(String.format("Line%d: Col%d error: unclosed string \"%s", NumOfLine, start, line.substring(start)));
                    return; // skip to next line and continue scanning from there
                }

                String str = line.substring(i, end + 1); // include both quote characters in the token value
                tokens.add(new Token("STRING_CONST", str, NumOfLine, i + 1));
                i = end + 1;
                continue;
            }

            // two-character REL_OP: == != <= >=  (must check before single-char cases)
            if (i + 1 < LengthOfLine)
            {
                String twoChar = "" + character + line.charAt(i + 1); // build two-character candidate string
                if (twoChar.equals("==") || twoChar.equals("!=") || twoChar.equals("<=") || twoChar.equals(">="))
                {
                    tokens.add(new Token("REL_OP", twoChar, NumOfLine, i + 1));
                    i += 2;
                    continue;
                }
            }

            // single-character REL_OP: < >
            if (character == '<' || character == '>')
            {
                tokens.add(new Token("REL_OP", String.valueOf(character), NumOfLine, i + 1));
                i++;
                continue;
            }

            // ASSIGN_OP: =
            if (character == '=')
            {
                tokens.add(new Token("ASSIGN_OP", "=", NumOfLine, i + 1));
                i++;
                continue;
            }

            // ARITH_OP: + - * /
            if ("+-*/".indexOf(character) != -1)
            {
                tokens.add(new Token("ARITH_OP", String.valueOf(character), NumOfLine, i + 1));
                i++;
                continue;
            }

            // DELIM: ( ) { } , ;
            if ("(){},:;".indexOf(character) != -1)
            {
                tokens.add(new Token("DELIM", String.valueOf(character), NumOfLine, i + 1));
                i++;
                continue;
            }

            // KEYWORD or IDENTIFIER: starts with a letter
            if (Character.isLetter(character))
            {
                int start = i + 1;                      // column of the first character
                StringBuilder word = new StringBuilder(); // accumulate word characters

                while (i < LengthOfLine && Character.isLetterOrDigit(line.charAt(i))) // read identifier characters
                {
                    word.append(line.charAt(i));
                    i++;
                }

                String wordStr = word.toString(); // finalize the collected word

                // check against the full keyword list from section 2.1
                if (wordStr.equals("int")    || wordStr.equals("double") || wordStr.equals("String") ||
                    wordStr.equals("if")     || wordStr.equals("else")   || wordStr.equals("while")  ||
                    wordStr.equals("return") || wordStr.equals("void"))
                {
                    tokens.add(new Token("KEYWORD", wordStr, NumOfLine, start));
                }
                else
                {
                    tokens.add(new Token("IDENTIFIER", wordStr, NumOfLine, start));
                }
                continue;
            }

            // INT_CONST or DOUBLE_CONST: starts with a digit
            if (Character.isDigit(character))
            {
                int start = i + 1;                     // column of the first digit
                StringBuilder num = new StringBuilder(); // accumulate digit characters

                while (i < LengthOfLine && Character.isDigit(line.charAt(i))) // collect consecutive digits
                {
                    num.append(line.charAt(i));
                    i++;
                }

                if (i < LengthOfLine && line.charAt(i) == '.') // decimal point found after digits
                {
                    num.append('.');
                    i++;

                    if (i < LengthOfLine && Character.isDigit(line.charAt(i))) // digits must follow the decimal (digit+.digit+)
                    {
                        while (i < LengthOfLine && Character.isDigit(line.charAt(i)))
                        {
                            num.append(line.charAt(i));
                            i++;
                        }
                        tokens.add(new Token("DOUBLE_CONST", num.toString(), NumOfLine, start));
                    }
                    else
                    {
                        recordError(String.format("Line%d: Col%d error: . (invalid token)", NumOfLine, i));
                    }
                }
                else
                {
                    if (i < LengthOfLine && Character.isLetter(line.charAt(i))) // letter immediately after a number is invalid
                    {
                        recordError(String.format("Line%d: Col%d error: %s%c (number followed directly by letter)", NumOfLine, start, num.toString(), line.charAt(i)));
                        i++;
                    }
                    else
                    {
                        tokens.add(new Token("INT_CONST", num.toString(), NumOfLine, start));
                    }
                }
                continue;
            }

            // standalone decimal point with no leading digits
            if (character == '.')
            {
                if (i + 1 < LengthOfLine && Character.isDigit(line.charAt(i + 1)))
                {
                    i++;
                    continue;
                }
                else
                {
                    recordError(String.format("Line%d: Col%d error: . (invalid token)", NumOfLine, i + 1));
                    i++;
                    continue;
                }
            }

            // anything else is an unrecognized character
            recordError(String.format("Line%d: Col%d error: %c not recognized", NumOfLine, i + 1, character));
            i++;
        }
    }
}
