package io.brackit.query.update.json.op;

import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.update.op.OpType;

/**
 * @author Johannes Lichtenberger
 */
public final class InsertIntoRecordOp implements ObjectUpdateOp, ContentOp {

  private final Object target;

  private Object source;

  private final boolean unrelated;

  public InsertIntoRecordOp(final Object target, final Object source) {
    this(target, source, false);
  }

  /** @param unrelated true if it is known that the content does not contain any object or array that is changed */
  public InsertIntoRecordOp(final Object target, final Object source, boolean unrelated) {
    this.target = target;
    this.source = source;
    this.unrelated = unrelated;
  }

  @Override
  public boolean isUnrelated() {
    return unrelated;
  }

  @Override
  public Object getTarget() {
    return target;
  }

  @Override
  public void apply() {
    for (int i = 0, length = source.len(); i < length; i++) {
      target.insert(source.name(i), source.value(i));
    }
  }

  Object getSource() {
    return source;
  }

  @Override
  public Sequence getContent() {
    return source;
  }

  @Override
  public void setContent(Sequence content) {
    source = (Object) content;
  }

  @Override
  public OpType getType() {
    return OpType.INSERT_INTO;
  }
}
