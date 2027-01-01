package io.brackit.query.expr;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import io.brackit.query.jdm.Stream;
import io.brackit.query.jdm.node.Node;

/** A store that counts its calls. It stands for one in which the comparison of two nodes is expensive. */
final class CountingNodes {
  /** Calls of cmp() and isAncestorOf(). */
  long comparisons;

  /** All calls. */
  long calls;

  /** The streams that are not closed yet. */
  int openStreams;

  Node<?> wrap(Node<?> node) {
    return (Node<?>) Proxy.newProxyInstance(CountingNodes.class.getClassLoader(),
                                            new Class<?>[] { Node.class },
                                            new Handler(node));
  }

  static Node<?> unwrap(Object node) {
    return Proxy.isProxyClass(node.getClass()) ? ((Handler) Proxy.getInvocationHandler(node)).node : (Node<?>) node;
  }

  private final class Handler implements InvocationHandler {
    final Node<?> node;

    Handler(Node<?> node) {
      this.node = node;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
      calls++;
      if (method.getName().equals("cmp") || method.getName().equals("isAncestorOf")) {
        comparisons++;
      }
      Object[] plain = args == null ? null : args.clone();
      for (int i = 0; plain != null && i < plain.length; i++) {
        plain[i] = plain[i] instanceof Node<?> ? unwrap(plain[i]) : plain[i];
      }
      Object result;
      try {
        result = method.invoke(node, plain);
      } catch (InvocationTargetException e) {
        throw e.getCause();
      }
      if (result == node) {
        return proxy;
      }
      return result instanceof Node<?> other
          ? wrap(other)
          : result instanceof Stream<?> stream ? wrap((Stream<?>) stream) : result;
    }
  }

  private Stream<Object> wrap(Stream<?> stream) {
    openStreams++;
    return new Stream<>() {
      private boolean isClosed;

      @Override
      public Object next() {
        Object next = stream.next();
        return next instanceof Node<?> node ? wrap(node) : next;
      }

      @Override
      public void close() {
        openStreams -= isClosed ? 0 : 1;
        isClosed = true;
        stream.close();
      }
    };
  }
}
