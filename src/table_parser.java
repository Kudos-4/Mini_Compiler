
import java.util.*;
import java.io.*;

// Design note: The original project used hardcoded LR tables for a 6-rule arithmetic grammar.
// The extended grammar (section 2.2) has ~30 rules spanning programs, functions, statements,
// and expressions, which would require hundreds of LALR(1) states to encode as static tables.
// Per the product manager clause in the spec, this parser uses recursive descent instead —
// each private method corresponds directly to one grammar rule, preserving full traceability
// to the grammar while remaining maintainable and debuggable.

public class table_parser
{

    // -------------------------------------------------------------------------
    // Parse Tree Node
    // -------------------------------------------------------------------------

    static class ParseNode
    {
        String label;                          // grammar symbol or token value
        List<ParseNode> children = new ArrayList<>();
        int line = -1, col = -1;              // source location, set for terminal (leaf) nodes

        ParseNode(String label)
        {
            this.label = label;
        }

        void addChild(ParseNode child)
        {
            if (child != null) children.add(child);
        }
    }


    // -------------------------------------------------------------------------
    // Token Stream State
    // -------------------------------------------------------------------------

    static List<Lex.Token> tokens; // full token stream from the lexer
    static int pos;                // current position in the token stream
    static boolean hasError;       // set to true if any syntax error is encountered


    // return the current token without consuming it
    static Lex.Token peek()
    {
        if (pos < tokens.size()) return tokens.get(pos);
        return null;
    }

    // return the token n positions ahead of current without consuming
    static Lex.Token peekAhead(int n)
    {
        int idx = pos + n;
        if (idx < tokens.size()) return tokens.get(idx);
        return null;
    }

    // consume and return the current token
    static Lex.Token consume()
    {
        if (pos < tokens.size()) return tokens.get(pos++);
        return null;
    }

    // true if current token matches both type and value
    static boolean check(String type, String value)
    {
        Lex.Token t = peek();
        return t != null && t.type.equals(type) && t.value.equals(value);
    }

    // true if current token matches type only
    static boolean checkType(String type)
    {
        Lex.Token t = peek();
        return t != null && t.type.equals(type);
    }

    // consume a token matching type+value, return a leaf node; report error if mismatch
    static ParseNode expect(String type, String value)
    {
        Lex.Token t = peek();
        if (t != null && t.type.equals(type) && t.value.equals(value))
        {
            consume();
            ParseNode node = new ParseNode(value);
            node.line = t.line;
            node.col  = t.col;
            return node;
        }
        syntaxError("'" + value + "'", t);
        return new ParseNode("ERROR");
    }

    // consume a token matching type only, return a leaf node labeled TYPE(value)
    static ParseNode expectType(String type)
    {
        Lex.Token t = peek();
        if (t != null && t.type.equals(type))
        {
            consume();
            ParseNode node = new ParseNode(type + "(" + t.value + ")");
            node.line = t.line;
            node.col  = t.col;
            return node;
        }
        syntaxError(type, t);
        return new ParseNode("ERROR");
    }

    // print a syntax error with line and column from the offending token
    static void syntaxError(String expected, Lex.Token found)
    {
        hasError = true;
        if (found != null)
        {
            System.out.printf("Line%d: Col%d syntax error: expected %s but found '%s'%n",
                    found.line, found.col, expected, found.value);
        }
        else
        {
            System.out.printf("Syntax error: expected %s but reached end of input%n", expected);
        }
    }


    // -------------------------------------------------------------------------
    // Grammar Rules — each method = one rule in section 2.2
    // -------------------------------------------------------------------------

    // program -> decl_list
    static ParseNode parseProgram()
    {
        ParseNode node = new ParseNode("program");
        node.addChild(parseDeclList());
        return node;
    }

    // decl_list -> decl { decl }   (one or more declarations)
    static ParseNode parseDeclList()
    {
        ParseNode node = new ParseNode("decl_list");
        node.addChild(parseDecl());
        while (isTypeSpec())
        {
            node.addChild(parseDecl());
        }
        return node;
    }

    // decl -> var_decl | func_decl
    // Disambiguation: type_spec IDENTIFIER ( => func_decl; otherwise var_decl
    static ParseNode parseDecl()
    {
        ParseNode node = new ParseNode("decl");
        Lex.Token afterIdent = peekAhead(2); // token after type_spec IDENTIFIER
        if (afterIdent != null && afterIdent.type.equals("DELIM") && afterIdent.value.equals("("))
        {
            node.addChild(parseFuncDecl());
        }
        else
        {
            node.addChild(parseVarDecl());
        }
        return node;
    }

    // var_decl -> type_spec IDENTIFIER ;
    //           | type_spec IDENTIFIER = expr ;
    static ParseNode parseVarDecl()
    {
        ParseNode node = new ParseNode("var_decl");
        node.addChild(parseTypeSpec());
        node.addChild(expectType("IDENTIFIER"));
        if (check("ASSIGN_OP", "="))
        {
            node.addChild(expect("ASSIGN_OP", "="));
            node.addChild(parseExpr());
        }
        node.addChild(expect("DELIM", ";"));
        return node;
    }

    // type_spec -> int | double | String | void
    static ParseNode parseTypeSpec()
    {
        ParseNode node = new ParseNode("type_spec");
        Lex.Token t = peek();
        if (t != null && t.type.equals("KEYWORD") &&
                (t.value.equals("int") || t.value.equals("double") ||
                 t.value.equals("String") || t.value.equals("void")))
        {
            consume();
            node.addChild(new ParseNode(t.value));
        }
        else
        {
            syntaxError("type specifier (int/double/String/void)", t);
        }
        return node;
    }

    // func_decl -> type_spec IDENTIFIER ( ) compound_stmt
    //            | type_spec IDENTIFIER ( param_list ) compound_stmt
    static ParseNode parseFuncDecl()
    {
        ParseNode node = new ParseNode("func_decl");
        node.addChild(parseTypeSpec());
        node.addChild(expectType("IDENTIFIER"));
        node.addChild(expect("DELIM", "("));
        if (!check("DELIM", ")"))
        {
            node.addChild(parseParamList());
        }
        node.addChild(expect("DELIM", ")"));
        node.addChild(parseCompoundStmt());
        return node;
    }

    // param_list -> param { , param }
    static ParseNode parseParamList()
    {
        ParseNode node = new ParseNode("param_list");
        node.addChild(parseParam());
        while (check("DELIM", ","))
        {
            node.addChild(expect("DELIM", ","));
            node.addChild(parseParam());
        }
        return node;
    }

    // param -> param_type IDENTIFIER
    static ParseNode parseParam()
    {
        ParseNode node = new ParseNode("param");
        node.addChild(parseParamType());
        node.addChild(expectType("IDENTIFIER"));
        return node;
    }

    // param_type -> int | double | String
    static ParseNode parseParamType()
    {
        ParseNode node = new ParseNode("param_type");
        Lex.Token t = peek();
        if (t != null && t.type.equals("KEYWORD") &&
                (t.value.equals("int") || t.value.equals("double") || t.value.equals("String")))
        {
            consume();
            node.addChild(new ParseNode(t.value));
        }
        else
        {
            syntaxError("parameter type (int/double/String)", t);
        }
        return node;
    }

    // compound_stmt -> { local_decls stmt_list }
    static ParseNode parseCompoundStmt()
    {
        ParseNode node = new ParseNode("compound_stmt");
        node.addChild(expect("DELIM", "{"));
        node.addChild(parseLocalDecls());
        node.addChild(parseStmtList());
        node.addChild(expect("DELIM", "}"));
        return node;
    }

    // local_decls -> { var_decl }   (zero or more; epsilon if none)
    static ParseNode parseLocalDecls()
    {
        ParseNode node = new ParseNode("local_decls");
        while (isTypeSpec())
        {
            node.addChild(parseVarDecl());
        }
        if (node.children.isEmpty())
        {
            node.addChild(new ParseNode("epsilon"));
        }
        return node;
    }

    // stmt_list -> { stmt }   (zero or more; epsilon if none)
    static ParseNode parseStmtList()
    {
        ParseNode node = new ParseNode("stmt_list");
        while (isStmtStart())
        {
            node.addChild(parseStmt());
        }
        if (node.children.isEmpty())
        {
            node.addChild(new ParseNode("epsilon"));
        }
        return node;
    }

    // stmt -> expr_stmt | compound_stmt | if_stmt | while_stmt | return_stmt
    static ParseNode parseStmt()
    {
        ParseNode node = new ParseNode("stmt");
        if (check("DELIM", "{"))
        {
            node.addChild(parseCompoundStmt());
        }
        else if (check("KEYWORD", "if"))
        {
            node.addChild(parseIfStmt());
        }
        else if (check("KEYWORD", "while"))
        {
            node.addChild(parseWhileStmt());
        }
        else if (check("KEYWORD", "return"))
        {
            node.addChild(parseReturnStmt());
        }
        else
        {
            node.addChild(parseExprStmt());
        }
        return node;
    }

    // if_stmt -> if ( expr ) compound_stmt
    //          | if ( expr ) compound_stmt else compound_stmt
    static ParseNode parseIfStmt()
    {
        ParseNode node = new ParseNode("if_stmt");
        node.addChild(expect("KEYWORD", "if"));
        node.addChild(expect("DELIM", "("));
        node.addChild(parseExpr());
        node.addChild(expect("DELIM", ")"));
        node.addChild(parseCompoundStmt());
        if (check("KEYWORD", "else"))
        {
            node.addChild(expect("KEYWORD", "else"));
            node.addChild(parseCompoundStmt());
        }
        return node;
    }

    // while_stmt -> while ( expr ) compound_stmt
    static ParseNode parseWhileStmt()
    {
        ParseNode node = new ParseNode("while_stmt");
        node.addChild(expect("KEYWORD", "while"));
        node.addChild(expect("DELIM", "("));
        node.addChild(parseExpr());
        node.addChild(expect("DELIM", ")"));
        node.addChild(parseCompoundStmt());
        return node;
    }

    // return_stmt -> return ; | return expr ;
    static ParseNode parseReturnStmt()
    {
        ParseNode node = new ParseNode("return_stmt");
        node.addChild(expect("KEYWORD", "return"));
        if (!check("DELIM", ";"))
        {
            node.addChild(parseExpr());
        }
        node.addChild(expect("DELIM", ";"));
        return node;
    }

    // expr_stmt -> expr ; | ;
    static ParseNode parseExprStmt()
    {
        ParseNode node = new ParseNode("expr_stmt");
        if (check("DELIM", ";"))
        {
            node.addChild(expect("DELIM", ";"));
        }
        else
        {
            node.addChild(parseExpr());
            node.addChild(expect("DELIM", ";"));
        }
        return node;
    }

    // expr -> lvalue = expr | simple_expr
    // Disambiguation: IDENTIFIER followed by = is an assignment; otherwise simple_expr
    static ParseNode parseExpr()
    {
        ParseNode node = new ParseNode("expr");
        Lex.Token next = peekAhead(1);
        if (checkType("IDENTIFIER") && next != null &&
                next.type.equals("ASSIGN_OP") && next.value.equals("="))
        {
            ParseNode lvalue = new ParseNode("lvalue");
            lvalue.addChild(expectType("IDENTIFIER"));
            node.addChild(lvalue);
            node.addChild(expect("ASSIGN_OP", "="));
            node.addChild(parseExpr());
        }
        else
        {
            node.addChild(parseSimpleExpr());
        }
        return node;
    }

    // simple_expr -> additive_expr REL_OP additive_expr | additive_expr
    static ParseNode parseSimpleExpr()
    {
        ParseNode node = new ParseNode("simple_expr");
        node.addChild(parseAdditiveExpr());
        if (checkType("REL_OP"))
        {
            Lex.Token op = consume();
            node.addChild(new ParseNode(op.value));
            node.addChild(parseAdditiveExpr());
        }
        return node;
    }

    // additive_expr -> term { (+|-) term }
    static ParseNode parseAdditiveExpr()
    {
        ParseNode node = new ParseNode("additive_expr");
        node.addChild(parseTerm());
        while (check("ARITH_OP", "+") || check("ARITH_OP", "-"))
        {
            Lex.Token op = consume();
            node.addChild(new ParseNode(op.value));
            node.addChild(parseTerm());
        }
        return node;
    }

    // term -> factor { (*|/) factor }
    static ParseNode parseTerm()
    {
        ParseNode node = new ParseNode("term");
        node.addChild(parseFactor());
        while (check("ARITH_OP", "*") || check("ARITH_OP", "/"))
        {
            Lex.Token op = consume();
            node.addChild(new ParseNode(op.value));
            node.addChild(parseFactor());
        }
        return node;
    }

    // factor -> ( expr ) | call | var | INT_CONST | DOUBLE_CONST | STRING_CONST
    // call -> IDENTIFIER ( ...   (IDENTIFIER followed by '(')
    // var  -> IDENTIFIER         (IDENTIFIER not followed by '(')
    static ParseNode parseFactor()
    {
        ParseNode node = new ParseNode("factor");
        Lex.Token t = peek();

        if (t == null)
        {
            syntaxError("expression", null);
            return node;
        }

        if (check("DELIM", "("))
        {
            node.addChild(expect("DELIM", "("));
            node.addChild(parseExpr());
            node.addChild(expect("DELIM", ")"));
        }
        else if (checkType("IDENTIFIER"))
        {
            Lex.Token after = peekAhead(1);
            if (after != null && after.type.equals("DELIM") && after.value.equals("("))
            {
                node.addChild(parseCall()); // IDENTIFIER ( ...
            }
            else
            {
                ParseNode var = new ParseNode("var");
                var.addChild(expectType("IDENTIFIER"));
                node.addChild(var);
            }
        }
        else if (checkType("INT_CONST"))
        {
            node.addChild(new ParseNode("INT_CONST(" + consume().value + ")"));
        }
        else if (checkType("DOUBLE_CONST"))
        {
            node.addChild(new ParseNode("DOUBLE_CONST(" + consume().value + ")"));
        }
        else if (checkType("STRING_CONST"))
        {
            node.addChild(new ParseNode("STRING_CONST(" + consume().value + ")"));
        }
        else
        {
            syntaxError("expression", t);
            consume(); // skip the unrecognized token to avoid an infinite loop
        }
        return node;
    }

    // call -> IDENTIFIER ( ) | IDENTIFIER ( arg_list )
    static ParseNode parseCall()
    {
        ParseNode node = new ParseNode("call");
        node.addChild(expectType("IDENTIFIER"));
        node.addChild(expect("DELIM", "("));
        if (!check("DELIM", ")"))
        {
            node.addChild(parseArgList());
        }
        node.addChild(expect("DELIM", ")"));
        return node;
    }

    // arg_list -> expr { , expr }
    static ParseNode parseArgList()
    {
        ParseNode node = new ParseNode("arg_list");
        node.addChild(parseExpr());
        while (check("DELIM", ","))
        {
            node.addChild(expect("DELIM", ","));
            node.addChild(parseExpr());
        }
        return node;
    }


    // -------------------------------------------------------------------------
    // Helper Predicates
    // -------------------------------------------------------------------------

    // true if the current token is a type keyword (can start a type_spec)
    static boolean isTypeSpec()
    {
        Lex.Token t = peek();
        return t != null && t.type.equals("KEYWORD") &&
               (t.value.equals("int") || t.value.equals("double") ||
                t.value.equals("String") || t.value.equals("void"));
    }

    // true if the current token can begin a statement
    // false if we see } (end of compound_stmt) or a type keyword (handled by local_decls)
    static boolean isStmtStart()
    {
        Lex.Token t = peek();
        if (t == null) return false;
        if (t.type.equals("DELIM") && t.value.equals("}")) return false;
        if (t.type.equals("KEYWORD") && (t.value.equals("int") || t.value.equals("double") ||
                t.value.equals("String") || t.value.equals("void"))) return false;
        return true;
    }


    // -------------------------------------------------------------------------
    // Parse Tree Printer
    // -------------------------------------------------------------------------

    // recursively print a node and its subtree using box-drawing characters
    static void printTree(ParseNode node, String prefix, boolean isLast)
    {
        String connector   = isLast ? "└── " : "├── "; // last child uses corner, others use branch
        String childPrefix = prefix + (isLast ? "    " : "│   "); // last child's subtree has no vertical bar
        System.out.println(prefix + connector + node.label); // print this node
        for (int i = 0; i < node.children.size(); i++)
        {
            printTree(node.children.get(i), childPrefix, i == node.children.size() - 1); // recurse on each child
        }
    }


    // -------------------------------------------------------------------------
    // Main
    // -------------------------------------------------------------------------

    public static void main(String[] args) throws IOException
    {
        Scanner sc = new Scanner(System.in); // read file name from the user
        System.out.print("Enter the name of the file: ");
        String fileName = sc.nextLine().trim(); // trim trailing whitespace from the input

        // --- Section 3.4.1: Token Stream ---
        tokens   = Lex.tokenizeFile(fileName); // lex the entire file into a token list
        pos      = 0;       // start reading from the first token
        hasError = false;   // no errors yet

        System.out.println("\n--- Token Stream ---");
        for (String lexErr : Lex.lexErrors)  // lexical errors belong in this section
            System.out.println(lexErr);
        for (Lex.Token t : tokens)
            System.out.println(t);

        // --- Section 3.4.2: Parse Tree ---
        ParseNode tree = parseProgram(); // run the recursive descent parser

        System.out.println("\n--- Parse Tree ---");
        if (!hasError)
        {
            System.out.println(tree.label); // print root label without a connector
            for (int i = 0; i < tree.children.size(); i++)
                printTree(tree.children.get(i), "", i == tree.children.size() - 1); // print each top-level child
        }
        else
        {
            System.out.println("(parse tree unavailable due to syntax errors)");
        }

        // --- Section 3.4.3 & 3.4.4: Semantic Analysis ---
        // only run on a clean parse tree; a broken tree produces misleading results
        if (!hasError)
        {
            SemanticAnalyzer.analyze(tree); // walk the tree and check declarations and types
        }
        SemanticAnalyzer.printSymbolTable();    // print all declared symbols
        SemanticAnalyzer.printSemanticIssues(); // print errors and warnings

        // --- Section 3.4.5: Summary ---
        int lexErrors   = Lex.lexErrorCount();       // number of lexical errors
        int parseErrors = hasError ? 1 : 0;          // 0 or 1 (syntax error flag)
        int semErrors   = SemanticAnalyzer.errorCount();   // undeclared / duplicate vars
        int semWarnings = SemanticAnalyzer.warningCount(); // type mismatch warnings

        System.out.println("\n--- Summary ---");
        System.out.printf("  Tokens:           %d%n", tokens.size());
        System.out.printf("  Lexical errors:   %d%n", lexErrors);
        System.out.printf("  Syntax errors:    %d%n", parseErrors);
        System.out.printf("  Semantic errors:  %d%n", semErrors);
        System.out.printf("  Warnings:         %d%n", semWarnings);
        System.out.printf("  Total errors:     %d%n", lexErrors + parseErrors + semErrors);
    }
}
