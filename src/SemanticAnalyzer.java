
import java.util.*;

public class SemanticAnalyzer
{

    // -------------------------------------------------------------------------
    // Symbol Entry — one record per declared variable/function
    // -------------------------------------------------------------------------

    static class SymbolEntry
    {
        String name;
        String type;
        int    scopeLevel; // depth of the scope where this symbol was declared
        int    line, col;

        SymbolEntry(String name, String type, int scopeLevel, int line, int col)
        {
            this.name       = name;
            this.type       = type;
            this.scopeLevel = scopeLevel;
            this.line       = line;
            this.col        = col;
        }
    }


    // -------------------------------------------------------------------------
    // State
    // -------------------------------------------------------------------------

    // stack of scopes; each scope maps variable name -> declared type
    // push on '{', pop on '}'
    static Deque<Map<String, String>> scopeStack = new ArrayDeque<>();

    // all declarations encountered, in order, for the symbol table output
    static List<SymbolEntry> symbolTable = new ArrayList<>();

    // collected errors and warnings, printed after analysis
    static List<String> errors   = new ArrayList<>();
    static List<String> warnings = new ArrayList<>();


    // -------------------------------------------------------------------------
    // Scope Management
    // -------------------------------------------------------------------------

    static void enterScope()
    {
        scopeStack.push(new LinkedHashMap<>()); // push a fresh map for the new scope
    }

    static void exitScope()
    {
        if (!scopeStack.isEmpty()) scopeStack.pop(); // discard the innermost scope on exit
    }

    static int scopeLevel()
    {
        return scopeStack.size(); // depth 1 = global, 2 = function body, etc.
    }


    // -------------------------------------------------------------------------
    // Declaration and Lookup
    // -------------------------------------------------------------------------

    // add a symbol to the current scope; report duplicate if already present
    static void declareVariable(String name, String type, int line, int col)
    {
        Map<String, String> current = scopeStack.peek();
        if (current.containsKey(name))
        {
            errors.add(String.format("Line%d: Col%d semantic error: duplicate declaration of '%s' in current scope",
                    line, col, name));
        }
        else
        {
            current.put(name, type);
            symbolTable.add(new SymbolEntry(name, type, scopeLevel(), line, col));
        }
    }

    // search all scopes from innermost outward; return type or null if not found
    static String lookupVariable(String name)
    {
        for (Map<String, String> scope : scopeStack)
        {
            if (scope.containsKey(name)) return scope.get(name);
        }
        return null;
    }

    // report an error if the identifier has not been declared in any visible scope
    static void checkUndeclared(String name, int line, int col)
    {
        if (lookupVariable(name) == null)
        {
            errors.add(String.format("Line%d: Col%d semantic error: undeclared variable '%s'",
                    line, col, name));
        }
    }


    // -------------------------------------------------------------------------
    // Entry Point
    // -------------------------------------------------------------------------

    public static void analyze(table_parser.ParseNode root)
    {
        scopeStack.clear();  // reset scope stack for a fresh analysis
        symbolTable.clear(); // clear previous symbol table entries
        errors.clear();      // clear previous errors
        warnings.clear();    // clear previous warnings

        enterScope(); // global scope
        analyzeNode(root); // walk the entire parse tree
        exitScope();
    }


    // -------------------------------------------------------------------------
    // Tree Walker — dispatch on node label
    // -------------------------------------------------------------------------

    static void analyzeNode(table_parser.ParseNode node)
    {
        if (node == null) return;

        switch (node.label)
        {
            case "var_decl":      analyzeVarDecl(node);      break;
            case "func_decl":     analyzeFuncDecl(node);     break;
            case "compound_stmt": analyzeCompoundStmt(node); break;
            case "lvalue":        analyzeLvalue(node);       break;
            case "factor":        analyzeFactor(node);       break;
            default:
                for (table_parser.ParseNode child : node.children)
                    analyzeNode(child);
        }
    }

    // -------------------------------------------------------------------------
    // Rule Handlers
    // -------------------------------------------------------------------------

    // var_decl -> type_spec IDENTIFIER [= expr] ;
    static void analyzeVarDecl(table_parser.ParseNode node)
    {
        String type = getTypeFromTypeSpec(node.children.get(0)); // extract declared type keyword
        table_parser.ParseNode identNode = node.children.get(1); // second child is the identifier
        String name = extractName(identNode.label);              // strip the IDENTIFIER(...) wrapper

        declareVariable(name, type, identNode.line, identNode.col); // register in current scope

        // find optional initializer and check for type mismatch
        for (int i = 2; i < node.children.size(); i++)
        {
            if (node.children.get(i).label.equals("="))
            {
                table_parser.ParseNode exprNode = node.children.get(i + 1); // expression after '='
                checkTypeMismatch(type, name, exprNode, identNode.line, identNode.col);
                analyzeNode(exprNode); // recurse for nested variable uses
                break;
            }
        }
    }

    // func_decl: register the function name in the outer scope, then push one shared
    // scope for both parameters and the function body so params are visible inside
    static void analyzeFuncDecl(table_parser.ParseNode node)
    {
        String type = getTypeFromTypeSpec(node.children.get(0)); // return type of the function
        table_parser.ParseNode identNode = node.children.get(1); // function name identifier node
        String name = extractName(identNode.label);              // raw function name string

        // register function name in the enclosing (outer) scope
        declareVariable(name, type, identNode.line, identNode.col);

        enterScope(); // shared scope for params + body

        for (table_parser.ParseNode child : node.children)
        {
            if (child.label.equals("param_list")) analyzeParamList(child); // add each param to scope
        }

        for (table_parser.ParseNode child : node.children)
        {
            // process compound_stmt body directly to avoid pushing a second scope
            if (child.label.equals("compound_stmt")) analyzeCompoundStmtBody(child);
        }

        exitScope(); // leave the function scope
    }

    // process compound_stmt's inner children without pushing a new scope
    // used by func_decl so parameters and local variables share the same scope level
    static void analyzeCompoundStmtBody(table_parser.ParseNode node)
    {
        for (table_parser.ParseNode child : node.children)
        {
            if (!child.label.equals("{") && !child.label.equals("}"))
                analyzeNode(child);
        }
    }

    // compound_stmt that is NOT a function body (e.g. if/while block) gets its own scope
    static void analyzeCompoundStmt(table_parser.ParseNode node)
    {
        enterScope();
        analyzeCompoundStmtBody(node);
        exitScope();
    }

    // add each parameter to the current (function) scope
    static void analyzeParamList(table_parser.ParseNode node)
    {
        for (table_parser.ParseNode child : node.children)
        {
            if (child.label.equals("param"))
            {
                // param -> param_type IDENTIFIER(...)
                String type = child.children.get(0).children.get(0).label; // param_type -> keyword
                table_parser.ParseNode identNode = child.children.get(1);  // identifier is the second child
                String name = extractName(identNode.label);                 // strip wrapper to get raw name
                declareVariable(name, type, identNode.line, identNode.col); // register in function scope
            }
        }
    }

    // lvalue -> IDENTIFIER (left side of assignment): must already be declared
    static void analyzeLvalue(table_parser.ParseNode node)
    {
        table_parser.ParseNode identNode = node.children.get(0);
        checkUndeclared(extractName(identNode.label), identNode.line, identNode.col);
    }

    // factor -> var | call | constants | (expr)
    // check identifier use for var and call; recurse for sub-expressions
    static void analyzeFactor(table_parser.ParseNode node)
    {
        for (table_parser.ParseNode child : node.children)
        {
            switch (child.label)
            {
                case "var":
                    // var -> IDENTIFIER(...)
                    table_parser.ParseNode varIdent = child.children.get(0);
                    checkUndeclared(extractName(varIdent.label), varIdent.line, varIdent.col);
                    break;

                case "call":
                    // call -> IDENTIFIER(...) ( [arg_list] )
                    table_parser.ParseNode callIdent = child.children.get(0);
                    checkUndeclared(extractName(callIdent.label), callIdent.line, callIdent.col);
                    for (table_parser.ParseNode callChild : child.children)
                    {
                        if (callChild.label.equals("arg_list")) analyzeNode(callChild);
                    }
                    break;

                default:
                    analyzeNode(child);
            }
        }
    }


    // -------------------------------------------------------------------------
    // Type Mismatch Check
    // -------------------------------------------------------------------------

    // warn if a simple constant initializer's type conflicts with the declared type
    static void checkTypeMismatch(String declaredType, String varName,
                                  table_parser.ParseNode exprNode, int line, int col)
    {
        String constType = getConstType(exprNode);
        if (constType == null) return; // complex expression — skip check

        boolean numericDecl  = declaredType.equals("int") || declaredType.equals("double");
        boolean stringDecl   = declaredType.equals("String");
        boolean numericConst = constType.equals("int")    || constType.equals("double");
        boolean stringConst  = constType.equals("String");

        if (numericDecl && stringConst)
        {
            warnings.add(String.format(
                    "Line%d: Col%d type mismatch warning: assigning String constant to %s variable '%s'",
                    line, col, declaredType, varName));
        }
        else if (stringDecl && numericConst)
        {
            warnings.add(String.format(
                    "Line%d: Col%d type mismatch warning: assigning %s constant to String variable '%s'",
                    line, col, constType, varName));
        }
    }

    // follow single-child wrapper nodes down to a constant leaf and return its type;
    // returns null for compound expressions (multiple children) since we can't simply infer type
    static String getConstType(table_parser.ParseNode node)
    {
        if (node == null) return null;
        if (node.label.startsWith("INT_CONST("))    return "int";
        if (node.label.startsWith("DOUBLE_CONST(")) return "double";
        if (node.label.startsWith("STRING_CONST(")) return "String";
        if (node.children.size() == 1) return getConstType(node.children.get(0));
        return null; // compound expression — no simple type to extract
    }


    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    // strip the IDENTIFIER(...) wrapper to get the raw name
    static String extractName(String label)
    {
        if (label.startsWith("IDENTIFIER(") && label.endsWith(")"))
            return label.substring(11, label.length() - 1);
        return label;
    }

    // get the keyword string from a type_spec node (e.g. "int", "double")
    static String getTypeFromTypeSpec(table_parser.ParseNode typeSpec)
    {
        if (!typeSpec.children.isEmpty()) return typeSpec.children.get(0).label;
        return "unknown";
    }


    // -------------------------------------------------------------------------
    // Output
    // -------------------------------------------------------------------------

    public static void printSymbolTable()
    {
        System.out.println("\n--- Symbol Table ---");
        if (symbolTable.isEmpty())
        {
            System.out.println("  (empty)"); // no declarations were found
            return;
        }
        System.out.printf("  %-20s %-12s %s%n", "Name", "Type", "Scope Level"); // header row
        System.out.println("  " + "-".repeat(42)); // separator line
        for (SymbolEntry e : symbolTable)
            System.out.printf("  %-20s %-12s %d%n", e.name, e.type, e.scopeLevel); // one row per symbol
    }

    public static void printSemanticIssues()
    {
        System.out.println("\n--- Semantic Errors / Warnings ---");
        if (errors.isEmpty() && warnings.isEmpty())
        {
            System.out.println("  None"); // clean program — no issues to report
            return;
        }
        for (String e : errors)   System.out.println("  ERROR:   " + e); // undeclared / duplicate
        for (String w : warnings) System.out.println("  WARNING: " + w); // type mismatches
    }

    public static int errorCount()   { return errors.size(); }   // called by table_parser for the summary
    public static int warningCount() { return warnings.size(); } // called by table_parser for the summary
}
