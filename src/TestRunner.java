
import java.io.*;
import java.util.*;

// Runs all 5 test cases automatically without requiring manual input.
// Each test calls the compiler pipeline directly, resets all static state
// between runs, prints the full output, and checks pass/fail conditions.
// Run from the project root: java -cp src TestRunner

public class TestRunner
{

    // expected outcome for each test case used for the pass/fail check
    static class TestCase
    {
        String name;
        String filePath;
        int    expectedLexErrors;
        int    expectedSyntaxErrors;   // 0 = none expected, 1 = at least one expected
        int    expectedSemErrors;
        int    expectedWarnings;

        TestCase(String name, String filePath,
                 int lexErr, int synErr, int semErr, int warnings)
        {
            this.name                 = name;
            this.filePath             = filePath;
            this.expectedLexErrors    = lexErr;
            this.expectedSyntaxErrors = synErr;
            this.expectedSemErrors    = semErr;
            this.expectedWarnings     = warnings;
        }
    }

    public static void main(String[] args)
    {
        List<TestCase> tests = new ArrayList<>(); // all five test cases

        tests.add(new TestCase(
                "Test 1 — No errors (factorial)",
                "tests/test1_no_errors.txt",
                0, 0, 0, 0)); // expects a completely clean output

        tests.add(new TestCase(
                "Test 2 — Lexical errors only",
                "tests/test2_lexical_errors.txt",
                2, 0, 0, 0)); // expects exactly 2 lex errors, no other errors

        tests.add(new TestCase(
                "Test 3 — Syntax errors only",
                "tests/test3_syntax_errors.txt",
                0, 1, 0, 0));   // 1 means "at least one syntax error expected"

        tests.add(new TestCase(
                "Test 4 — Semantic errors",
                "tests/test4_semantic_errors.txt",
                0, 0, 2, 1)); // expects 2 semantic errors and 1 type mismatch warning

        tests.add(new TestCase(
                "Test 5 — if/else and while",
                "tests/test5_if_while.txt",
                0, 0, 0, 0)); // expects a completely clean output

        // --- run all tests ---
        int passed = 0;
        int failed = 0;
        List<String> failedNames = new ArrayList<>(); // names of any tests that did not pass

        for (TestCase tc : tests)
        {
            boolean ok = runTest(tc); // run one test and check its result
            if (ok) passed++;
            else  { failed++; failedNames.add(tc.name); } // record the failure
        }

        // --- overall result ---
        printBanner("TEST SUITE SUMMARY");
        System.out.printf("  Passed: %d / %d%n", passed, tests.size());
        if (failed > 0)
        {
            System.out.println("  Failed tests:");
            for (String n : failedNames) System.out.println("    - " + n); // list each failing test
        }
        else
        {
            System.out.println("  All tests passed.");
        }
        System.out.println("=".repeat(72));
    }


    // -------------------------------------------------------------------------
    // Run a single test: reset state, lex, parse, analyse, print, check result
    // -------------------------------------------------------------------------

    static boolean runTest(TestCase tc)
    {
        printBanner(tc.name);
        System.out.println("  File: " + tc.filePath);
        System.out.println();

        // --- reset all static state from previous run ---
        Lex.inBlockComment = false;  // clear block comment carry-over from last test
        Lex.lexErrors.clear();       // clear lex error list from last test
        table_parser.pos      = 0;   // rewind token stream cursor
        table_parser.hasError = false; // clear syntax error flag

        // --- check the file exists before trying to lex ---
        File f = new File(tc.filePath); // resolve the path relative to working directory
        if (!f.exists())
        {
            System.out.println("  ERROR: file not found — " + tc.filePath);
            System.out.println();
            return false; // nothing to test if the input file is missing
        }

        // --- 3.4.1  Token Stream ---
        try
        {
            table_parser.tokens = Lex.tokenizeFile(tc.filePath); // lex the test file
        }
        catch (IOException e)
        {
            System.out.println("  IO ERROR reading file: " + e.getMessage());
            return false; // I/O failure counts as a test failure
        }

        System.out.println("--- Token Stream ---");
        for (String lexErr : Lex.lexErrors)  // lexical errors belong in this section
            System.out.println(lexErr);
        for (Lex.Token t : table_parser.tokens)
            System.out.println(t); // print each token on its own line

        // --- 3.4.2  Parse Tree ---
        table_parser.ParseNode tree = table_parser.parseProgram(); // run the parser

        System.out.println("\n--- Parse Tree ---");
        if (!table_parser.hasError)
        {
            System.out.println(tree.label); // print root "program" label
            for (int i = 0; i < tree.children.size(); i++)
                table_parser.printTree(tree.children.get(i), "",
                        i == tree.children.size() - 1); // print subtree for each top-level child
        }
        else
        {
            System.out.println("(parse tree unavailable due to syntax errors)");
        }

        // --- 3.4.3 & 3.4.4  Semantic Analysis ---
        // only run on a clean parse tree; a broken tree produces misleading results
        if (!table_parser.hasError)
        {
            SemanticAnalyzer.analyze(tree); // walk tree, check declarations and types
        }
        SemanticAnalyzer.printSymbolTable();    // print all declared symbols
        SemanticAnalyzer.printSemanticIssues(); // print errors and warnings

        // --- 3.4.5  Summary ---
        int lexErrors   = Lex.lexErrorCount();           // count of unrecognized characters
        int parseErrors = table_parser.hasError ? 1 : 0; // 0 or 1 syntax error flag
        int semErrors   = SemanticAnalyzer.errorCount();   // undeclared / duplicate errors
        int semWarnings = SemanticAnalyzer.warningCount(); // type mismatch warnings

        System.out.println("\n--- Summary ---");
        System.out.printf("  Tokens:           %d%n", table_parser.tokens.size());
        System.out.printf("  Lexical errors:   %d%n", lexErrors);
        System.out.printf("  Syntax errors:    %d%n", parseErrors);
        System.out.printf("  Semantic errors:  %d%n", semErrors);
        System.out.printf("  Warnings:         %d%n", semWarnings);
        System.out.printf("  Total errors:     %d%n", lexErrors + parseErrors + semErrors);

        // --- pass/fail check ---
        boolean pass =
                lexErrors   == tc.expectedLexErrors    &&
                semErrors   == tc.expectedSemErrors     &&
                semWarnings == tc.expectedWarnings      &&
                (tc.expectedSyntaxErrors == 0
                        ? parseErrors == 0          // expected clean parse
                        : parseErrors >= 1);        // expected at least one syntax error

        System.out.println();
        System.out.println(pass ? "  RESULT: PASS" : "  RESULT: FAIL");
        System.out.println("-".repeat(72));
        System.out.println();

        return pass; // true = test matched all expected error counts
    }


    // -------------------------------------------------------------------------
    // Utility
    // -------------------------------------------------------------------------

    static void printBanner(String title)
    {
        System.out.println("=".repeat(72)); // top border
        System.out.println("  " + title);  // centered title text
        System.out.println("=".repeat(72)); // bottom border
    }
}
