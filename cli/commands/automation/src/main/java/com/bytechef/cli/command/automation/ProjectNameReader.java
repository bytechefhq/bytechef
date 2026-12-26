/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.cli.command.automation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
final class ProjectNameReader {

    private static final String NAME = "name";
    private static final String NAMESPACE = "SimpleNamespace";
    private static final String TYPES = "types";
    private static final Set<String> DECLARATIONS = Set.of("const", "let", "var");
    private static final Set<String> INDIRECT_ACCESS = Set.of(
        "Function", "__import__", "__main__", "constructor", "eval", "exec", "globalThis", "globals", "importlib",
        "locals", "sys", "this", "vars", "window");
    private static final Set<String> KEYWORDS_BEFORE_EXPRESSION = Set.of(
        "await", "case", "delete", "do", "else", "in", "instanceof", "new", "of", "return", "throw", "typeof", "void",
        "yield");
    private static final Pattern WORD_SEPARATOR = Pattern.compile("[^\\p{Alnum}_$]");

    private final Deque<String> openings = new ArrayDeque<>();
    private final boolean python;
    private final String source;
    private final List<Token> tokens = new ArrayList<>();
    private int position;

    private ProjectNameReader(String source, boolean python) {
        this.source = source;
        this.python = python;
    }

    static Optional<String> read(String fileName, String source) {
        boolean python = fileName.endsWith(".py");

        if (!python && !fileName.endsWith(".js")) {
            return Optional.empty();
        }

        ProjectNameReader projectNameReader = new ProjectNameReader(source.replace("\r\n", "\n"), python);

        try {
            projectNameReader.tokenize();

            return Optional.ofNullable(projectNameReader.findName());
        } catch (UnreadableSourceException exception) {
            return Optional.empty();
        }
    }

    private String findName() {
        if (python && !isNamespaceUnchanged()) {
            return null;
        }

        List<List<Token>> statements = readStatements();

        if (statements.isEmpty()) {
            return null;
        }

        List<Token> lastStatement = statements.getLast();

        if (!isTopLevel(lastStatement)) {
            return null;
        }

        if (lastStatement.size() > 1) {
            return python || isGrouped(lastStatement) ? readLiteral(lastStatement) : null;
        }

        Token variable = lastStatement.getFirst();

        if (variable.type() != TokenType.WORD || hasIndirectAccess() || countWord(variable.text()) != 2) {
            return null;
        }

        return statements.stream()
            .filter(statement -> isTopLevel(statement) && isDeclaration(statement, variable))
            .findFirst()
            .map(statement -> readLiteral(statement.subList(declarationStart(statement) + 2, statement.size())))
            .orElse(null);
    }

    private List<List<Token>> readStatements() {
        List<List<Token>> statements = new ArrayList<>();
        List<Token> statement = new ArrayList<>();
        int depth = 0;

        for (Token token : tokens) {
            boolean end = depth == 0 && (python ? token.type() == TokenType.LINE_END : token.isSymbol(";"));

            if (!end) {
                statement.add(token);
            }

            if (token.isOpening()) {
                depth++;
            } else if (token.isClosing()) {
                depth--;

                end = !python && depth == 0 && token.isSymbol("}") && isFunction(statement);
            }

            if (end && !statement.isEmpty()) {
                statements.add(statement);

                statement = new ArrayList<>();
            }
        }

        if (!statement.isEmpty()) {
            statements.add(statement);
        }

        return statements;
    }

    private boolean isTopLevel(List<Token> statement) {
        Token first = statement.getFirst();

        return !python || first.lineStart();
    }

    private boolean isDeclaration(List<Token> statement, Token variable) {
        int start = declarationStart(statement);

        return statement.size() > start + 2 && tokenAt(statement, start).isWord(variable.text()) &&
            tokenAt(statement, start + 1).isSymbol("=");
    }

    private int declarationStart(List<Token> statement) {
        Token first = statement.getFirst();

        return !python && first.type() == TokenType.WORD && DECLARATIONS.contains(first.text()) ? 1 : 0;
    }

    private static boolean isFunction(List<Token> statement) {
        Token first = statement.getFirst();

        return first.isWord("function") ||
            (first.isWord("async") && tokenAt(statement, 1).isWord("function"));
    }

    private static boolean isGrouped(List<Token> statement) {
        return statement.getFirst()
            .isSymbol("(") && findClosing(statement, 0) == statement.size() - 1;
    }

    private String readLiteral(List<Token> literal) {
        List<Token> tokens = literal;

        while (tokens.size() > 1 && isGrouped(tokens)) {
            tokens = tokens.subList(1, tokens.size() - 1);
        }

        int opening = 0;

        if (python) {
            if (tokenAt(tokens, 0).isWord(TYPES) && tokenAt(tokens, 1).isSymbol(".")) {
                opening = 2;
            }

            if (tokenAt(tokens, opening).isWord(NAMESPACE)) {
                opening++;
            } else if (opening > 0) {
                return null;
            }
        }

        boolean namespace = opening > 0;

        if (namespace && hasIndirectAccess()) {
            return null;
        }

        if (!tokenAt(tokens, opening).isSymbol(namespace ? "(" : "{") ||
            findClosing(tokens, opening) != tokens.size() - 1) {

            return null;
        }

        return readName(readEntries(tokens.subList(opening + 1, tokens.size() - 1)), namespace);
    }

    private static List<List<Token>> readEntries(List<Token> tokens) {
        List<List<Token>> entries = new ArrayList<>();
        int depth = 0;
        int start = 0;

        for (int index = 0; index < tokens.size(); index++) {
            Token token = tokens.get(index);

            if (token.isOpening()) {
                depth++;
            } else if (token.isClosing()) {
                depth--;
            } else if (depth == 0 && token.isSymbol(",")) {
                entries.add(tokens.subList(start, index));

                start = index + 1;
            }
        }

        if (start < tokens.size()) {
            entries.add(tokens.subList(start, tokens.size()));
        }

        return entries;
    }

    private String readName(List<List<Token>> entries, boolean namespace) {
        String name = null;

        for (List<Token> entry : entries) {
            if (!isPlainEntry(entry, namespace)) {
                return null;
            }

            Token key = entry.getFirst();

            if (!NAME.equals(key.text())) {
                continue;
            }

            if (name != null || entry.size() != 3 || entry.getLast()
                .type() != TokenType.TEXT) {

                return null;
            }

            name = entry.getLast()
                .text();
        }

        return name;
    }

    private boolean isPlainEntry(List<Token> entry, boolean namespace) {
        Token key = tokenAt(entry, 0);
        Token next = tokenAt(entry, 1);

        if (namespace) {
            return key.type() == TokenType.WORD && next.isSymbol("=") && entry.size() > 2;
        }

        if (python) {
            return key.type() == TokenType.TEXT && next.isSymbol(":") && entry.size() > 2;
        }

        if (key.type() != TokenType.TEXT && key.type() != TokenType.WORD) {
            return false;
        }

        if (next.isSymbol(":")) {
            return entry.size() > 2;
        }

        boolean shorthand = key.type() == TokenType.WORD && entry.size() == 1;
        boolean method = next.isSymbol("(") && entry.getLast()
            .isSymbol("}");

        return shorthand || method;
    }

    private boolean isNamespaceUnchanged() {
        for (int index = 0; index < tokens.size(); index++) {
            Token token = tokens.get(index);
            Token previous = tokenAt(tokens, index - 1);
            Token next = tokenAt(tokens, index + 1);

            if (token.isSymbol("*") && previous.isWord("import")) {
                return false;
            }

            if (token.isWord(TYPES) && !isTypesModule(index, previous, next)) {
                return false;
            }

            if (token.isWord(NAMESPACE) && !isNamespaceClass(index, previous, next)) {
                return false;
            }
        }

        return true;
    }

    private boolean isTypesModule(int index, Token previous, Token next) {
        if (previous.isWord("import")) {
            return previous.lineStart() && isImportEnd(next);
        }

        if (previous.isWord("from")) {
            return previous.lineStart() && next.isWord("import");
        }

        return !previous.isSymbol(".") && next.isSymbol(".") && !tokenAt(tokens, index + 3).isSymbol("=");
    }

    private boolean isNamespaceClass(int index, Token previous, Token next) {
        if (previous.isWord("import")) {
            return tokenAt(tokens, index - 2).isWord(TYPES) && tokenAt(tokens, index - 3).isWord("from") &&
                isImportEnd(next);
        }

        if (previous.isSymbol(".") && !tokenAt(tokens, index - 2).isWord(TYPES)) {
            return false;
        }

        return next.isSymbol("(") && !previous.isWord("class") && !previous.isWord("def");
    }

    private static boolean isImportEnd(Token token) {
        return token.type() == TokenType.END || token.type() == TokenType.LINE_END;
    }

    private boolean hasIndirectAccess() {
        return INDIRECT_ACCESS.stream()
            .anyMatch(word -> countWord(word) > 0);
    }

    private long countWord(String word) {
        return tokens.stream()
            .map(Token::words)
            .flatMap(Collection::stream)
            .filter(word::equals)
            .count();
    }

    private static int findClosing(List<Token> tokens, int opening) {
        int depth = 0;

        for (int index = opening; index < tokens.size(); index++) {
            Token token = tokens.get(index);

            if (token.isOpening()) {
                depth++;
            } else if (token.isClosing()) {
                depth--;
            }

            if (depth == 0) {
                return index;
            }
        }

        return -1;
    }

    private static Token tokenAt(List<Token> tokens, int index) {
        return index >= 0 && index < tokens.size() ? tokens.get(index) : new Token(TokenType.END, "", "", false);
    }

    private void tokenize() {
        while (position < source.length()) {
            char character = source.charAt(position);

            if (python && character == '\n') {
                position++;

                if (openings.isEmpty()) {
                    tokens.add(new Token(TokenType.LINE_END, "", "", false));
                }
            } else if (character == '\n' || character == ' ' || character == '\t') {
                position++;
            } else if (isCommentStart()) {
                skipComment();
            } else if (character == '"' || character == '\'' || (character == '`' && !python)) {
                tokens.add(readText(character));
            } else if (character > '~' || character < ' ' || character == '\\' || (python && character == ';')) {
                throw new UnreadableSourceException();
            } else if (Character.isJavaIdentifierStart(character)) {
                tokens.add(readWord());
            } else if (character == '/' && !python && isRegularExpression()) {
                skipRegularExpression();
            } else {
                readSymbol(character);
            }
        }

        if (!openings.isEmpty()) {
            throw new UnreadableSourceException();
        }
    }

    private boolean isLineStart() {
        return position == 0 || source.charAt(position - 1) == '\n';
    }

    private boolean isCommentStart() {
        return python ? source.startsWith("#", position)
            : source.startsWith("//", position) || source.startsWith("/*", position);
    }

    private void skipComment() {
        boolean block = !python && source.startsWith("/*", position);
        int end = source.indexOf(block ? "*/" : "\n", position + (block ? 2 : 1));

        if (end < 0 && block) {
            throw new UnreadableSourceException();
        }

        int commentEnd = end < 0 ? source.length() : end;
        String comment = source.substring(position, commentEnd);

        if (!block && (comment.contains("\r") || comment.contains("\u2028") || comment.contains("\u2029"))) {
            throw new UnreadableSourceException();
        }

        position = commentEnd + (block ? 2 : 0);
    }

    private Token readWord() {
        boolean lineStart = isLineStart();
        int start = position;

        while (position < source.length() && isWordPart(source.charAt(position))) {
            position++;
        }

        String word = source.substring(start, position);

        return new Token(TokenType.WORD, word, word, lineStart);
    }

    private static boolean isWordPart(char character) {
        return character <= '~' && character >= ' ' && Character.isJavaIdentifierPart(character);
    }

    private void readSymbol(char character) {
        if (source.startsWith("<!--", position) || source.startsWith("-->", position)) {
            throw new UnreadableSourceException();
        }

        boolean lineStart = isLineStart();
        String symbol = List.of("===", "!==", "==", "!=", "<=", ">=", "=>", ":=")
            .stream()
            .filter(operator -> source.startsWith(operator, position))
            .findFirst()
            .orElse(String.valueOf(character));
        Token token = new Token(TokenType.SYMBOL, symbol, "", lineStart);

        if (token.isOpening()) {
            openings.push(symbol);
        } else if (token.isClosing() && (openings.isEmpty() || !token.closes(openings.pop()))) {
            throw new UnreadableSourceException();
        }

        tokens.add(token);

        position += symbol.length();
    }

    private Token readText(char quote) {
        String tripleQuote = String.valueOf(quote)
            .repeat(3);
        String end = python && source.startsWith(tripleQuote, position) ? tripleQuote : String.valueOf(quote);
        boolean lineStart = isLineStart();
        boolean multiline = quote == '`' || end.length() == 3;
        boolean prefixed = python && position > 0 && isWordPart(source.charAt(position - 1));
        boolean computed = prefixed;
        StringBuilder text = new StringBuilder();

        position += end.length();

        int start = position;

        while (!source.startsWith(end, position)) {
            char character = readCharacter();

            if (character == '\n' && !multiline) {
                throw new UnreadableSourceException();
            }

            if (character == '\\') {
                char escaped = readCharacter();

                if (escaped == 'u' && position + 4 <= source.length() && isHexadecimal(position, 4)) {
                    text.append((char) Integer.parseInt(source.substring(position, position + 4), 16));

                    position += 4;
                } else if (escaped == '\\' || escaped == '"' || escaped == '\'') {
                    text.append(escaped);
                } else {
                    computed = true;
                }
            } else if (quote == '`' && character == '$' && source.startsWith("{", position)) {
                computed = true;

                skipTemplateValue();
            } else {
                text.append(character);
            }
        }

        String raw = source.substring(start, position);

        if (prefixed && count(raw, '{') != count(raw, '}')) {
            throw new UnreadableSourceException();
        }

        position += end.length();

        return computed ? new Token(TokenType.COMPUTED_TEXT, "", raw, lineStart)
            : new Token(TokenType.TEXT, text.toString(), "", lineStart);
    }

    private static long count(String text, char character) {
        return text.chars()
            .filter(curCharacter -> curCharacter == character)
            .count();
    }

    private boolean isHexadecimal(int start, int length) {
        return source.substring(start, start + length)
            .chars()
            .allMatch(character -> Character.digit(character, 16) >= 0);
    }

    private char readCharacter() {
        if (position >= source.length()) {
            throw new UnreadableSourceException();
        }

        return source.charAt(position++);
    }

    private void skipTemplateValue() {
        int depth = 0;

        do {
            char character = readCharacter();

            if (character == '{') {
                depth++;
            } else if (character == '}') {
                depth--;
            } else if (character == '"' || character == '\'' || character == '`') {
                position--;

                readText(character);
            } else if (character == '/' && isSlashOnRestOfLine(position)) {
                throw new UnreadableSourceException();
            }
        } while (depth > 0);
    }

    private boolean isSlashOnRestOfLine(int start) {
        int lineEnd = source.indexOf('\n', start);
        String rest = source.substring(start, lineEnd < 0 ? source.length() : lineEnd);

        return rest.contains("/") || rest.startsWith("*");
    }

    private boolean isRegularExpression() {
        Token previous = tokenAt(tokens, tokens.size() - 1);
        Token beforePrevious = tokenAt(tokens, tokens.size() - 2);
        boolean keyword = previous.type() == TokenType.WORD && KEYWORDS_BEFORE_EXPRESSION.contains(previous.text());
        boolean doubled = (previous.isSymbol("+") || previous.isSymbol("-")) &&
            beforePrevious.isSymbol(previous.text());

        if (previous.isSymbol(")") || previous.isSymbol("}") || previous.isSymbol(".") || doubled ||
            (keyword && beforePrevious.isSymbol("."))) {

            if (isSlashOnRestOfLine(position + 1)) {
                throw new UnreadableSourceException();
            }

            return false;
        }

        return switch (previous.type()) {
            case END -> true;
            case WORD -> keyword;
            case SYMBOL -> !previous.isSymbol("]") && !Character.isDigit(previous.text()
                .charAt(0));
            default -> false;
        };
    }

    private void skipRegularExpression() {
        boolean characterClass = false;
        boolean lineStart = isLineStart();

        position++;

        while (true) {
            char character = readCharacter();

            if (character == '\n' || (character == '[' && characterClass)) {
                throw new UnreadableSourceException();
            }

            if (character == '\\') {
                readCharacter();
            } else if (character == '[') {
                characterClass = true;
            } else if (character == ']') {
                characterClass = false;
            } else if (character == '/' && !characterClass) {
                break;
            }
        }

        tokens.add(new Token(TokenType.COMPUTED_TEXT, "", "", lineStart));
    }

    private enum TokenType {

        COMPUTED_TEXT, END, LINE_END, SYMBOL, TEXT, WORD
    }

    private record Token(TokenType type, String text, String code, boolean lineStart) {

        boolean closes(String opening) {
            return switch (opening) {
                case "(" -> isSymbol(")");
                case "[" -> isSymbol("]");
                default -> isSymbol("}");
            };
        }

        boolean isClosing() {
            return isSymbol("}") || isSymbol(")") || isSymbol("]");
        }

        boolean isOpening() {
            return isSymbol("{") || isSymbol("(") || isSymbol("[");
        }

        boolean isSymbol(String symbol) {
            return type == TokenType.SYMBOL && text.equals(symbol);
        }

        boolean isWord(String word) {
            return type == TokenType.WORD && text.equals(word);
        }

        List<String> words() {
            return List.of(WORD_SEPARATOR.split(code));
        }
    }

    private static final class UnreadableSourceException extends RuntimeException {
    }
}
