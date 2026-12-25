package test.unit.gov.nist.javax.sip.stack;

import gov.nist.javax.sip.SipStackImpl;
import gov.nist.javax.sip.stack.NIOHandler;
import gov.nist.javax.sip.stack.NioTcpMessageProcessor;
import junit.framework.TestCase;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.channels.SocketChannel;
import java.util.Properties;
import java.util.UUID;

/** Real loopback sockets: opening a usable connection must retain it in the handler cache. */
public class NIOHandlerConnectionCacheTest extends TestCase {
    public void testPendingConnectionIsReused() throws Exception {
        assertConnectionReused("NONBLOCKING");
    }

    public void testConnectedSocketIsReused() throws Exception {
        assertConnectionReused("BLOCKING");
    }

    public void testClosedSocketIsReplaced() throws Exception {
        try (Fixture fixture = new Fixture("NONBLOCKING")) {
            SocketChannel first = fixture.handler.createOrReuseSocket(fixture.address, fixture.peer.getLocalPort());
            first.close();
            SocketChannel replacement = fixture.handler.createOrReuseSocket(fixture.address, fixture.peer.getLocalPort());
            try {
                assertNotSame(first, replacement);
                assertTrue(replacement.isOpen());
                assertSame(replacement, fixture.handler.createOrReuseSocket(fixture.address, fixture.peer.getLocalPort()));
            } finally { replacement.close(); }
        }
    }

    private void assertConnectionReused(String mode) throws Exception {
        try (Fixture fixture = new Fixture(mode)) {
            SocketChannel first = fixture.handler.createOrReuseSocket(fixture.address, fixture.peer.getLocalPort());
            SocketChannel second = null;
            try {
                assertTrue(first.isOpen());
                assertTrue(first.isConnected() || first.isConnectionPending());
                second = fixture.handler.createOrReuseSocket(fixture.address, fixture.peer.getLocalPort());
                assertSame("Usable connection was removed before a second send", first, second);
            } finally {
                first.close();
                if (second != null) second.close();
            }
        }
    }

    private static final class Fixture implements AutoCloseable {
        final InetAddress address = InetAddress.getByName("127.0.0.1");
        final ServerSocket peer = new ServerSocket(0, 8, address);
        final SipStackImpl stack;
        final Processor processor;
        final NIOHandler handler;

        Fixture(String mode) throws Exception {
            Properties properties = new Properties();
            properties.setProperty("javax.sip.STACK_NAME", "nio-cache-" + UUID.randomUUID());
            properties.setProperty("javax.sip.IP_ADDRESS", address.getHostAddress());
            properties.setProperty("gov.nist.javax.sip.NIO_BLOCKING_MODE", mode);
            properties.setProperty("gov.nist.javax.sip.TRACE_LEVEL", "0");
            stack = new SipStackImpl(properties);
            processor = new Processor(address, stack);
            processor.start();
            handler = processor.handler();
        }

        public void close() throws Exception {
            try { processor.stop(); }
            finally { stack.stop(); peer.close(); }
        }
    }

    private static final class Processor extends NioTcpMessageProcessor {
        Processor(InetAddress address, SipStackImpl stack) { super(address, stack, 0); }
        NIOHandler handler() { return nioHandler; }
    }
}
