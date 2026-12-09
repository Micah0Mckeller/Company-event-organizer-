package Event.Java.backend;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** FIFO event queue with constant-time lookup and removal by event UUID. */
public class EventQueue {
    private final Map<String, Node> eventsById = new HashMap<>();
    private Node first;
    private Node last;

    /** Appends an event to the end of the queue. */
    public void add(EventRecord event) {
        Node node = new Node(event);
        if (last == null) {
            first = node;
        } else {
            last.next = node;
            node.previous = last;
        }
        last = node;
        eventsById.put(event.id(), node);
    }

    /** Returns the event associated with a UUID. */
    public Optional<EventRecord> findById(String id) {
        Node node = eventsById.get(id);
        return node == null ? Optional.empty() : Optional.of(node.event);
    }

    /** Removes and returns the event at the head of the queue. */
    public Optional<EventRecord> removeFirst() {
        return first == null ? Optional.empty() : remove(first);
    }

    /** Removes and returns the event with the requested UUID. */
    public Optional<EventRecord> removeById(String id) {
        Node node = eventsById.get(id);
        return node == null ? Optional.empty() : remove(node);
    }

    /** Returns an immutable snapshot in FIFO order. */
    public List<EventRecord> values() {
        List<EventRecord> events = new ArrayList<>(eventsById.size());
        for (Node node = first; node != null; node = node.next) {
            events.add(node.event);
        }
        return List.copyOf(events);
    }

    private Optional<EventRecord> remove(Node node) {
        if (node.previous == null) {
            first = node.next;
        } else {
            node.previous.next = node.next;
        }

        if (node.next == null) {
            last = node.previous;
        } else {
            node.next.previous = node.previous;
        }

        eventsById.remove(node.event.id());
        return Optional.of(node.event);
    }

    private static final class Node {
        private final EventRecord event;
        private Node previous;
        private Node next;

        private Node(EventRecord event) {
            this.event = event;
        }
    }
}
