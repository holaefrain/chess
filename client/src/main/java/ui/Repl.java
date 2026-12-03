package ui;

import client.ServerFacade;

import java.util.Scanner;

//reads lines and prints results; the only class that touches the console
public class Repl {
    private final ChessClient client;

    //server messages arrive on another thread and are printed through this class too
    public Repl(ServerFacade facade) {
        client = new ChessClient(facade, this::showServerMessage);
    }

    public void run() {
        System.out.println("♕ Welcome to 240 Chess. Type help to get started.");
        System.out.print(prompt());
        Scanner scanner = new Scanner(System.in);
        //end of input (ctrl-D) has no next line, so leave instead of crashing
        while (client.state() != ChessClient.State.QUIT && scanner.hasNextLine()) {
            respond(scanner.nextLine());
        }
    }

    //holds the console so a server message cannot land between a result and its prompt
    private synchronized void respond(String line) {
        System.out.println(evalSafely(line));
        if (client.state() != ChessClient.State.QUIT) {
            System.out.print(prompt());
        }
    }

    //replaces the waiting prompt with the message, then puts the prompt back
    private synchronized void showServerMessage(String message) {
        System.out.print(EscapeSequences.ERASE_LINE + "\r" + message + "\n" + prompt());
    }

    private String prompt() {
        String label = switch (client.state()) {
            case SIGNED_IN -> "LOGGED_IN";
            case IN_GAME -> "IN_GAME";
            default -> "LOGGED_OUT";
        };
        return "\n[" + label + "] >>> ";
    }

    //safety net so an unexpected bug shows a message, never a stack trace
    private String evalSafely(String line) {
        try {
            return client.eval(line);
        } catch (RuntimeException ex) {
            return "Something went wrong. Please try again.";
        }
    }
}