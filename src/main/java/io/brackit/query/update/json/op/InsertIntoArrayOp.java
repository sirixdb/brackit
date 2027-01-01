package io.brackit.query.update.json.op;

import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.update.op.OpType;

/**
 * @author Johannes Lichtenberger
 */
public class InsertIntoArrayOp implements ArrayPositionOp, ContentOp {

  private final Array target;

  private Sequence source;

  private final int position;

  public InsertIntoArrayOp(final Array target, final Sequence source, final int position) {
    this.target = target;
    this.source = source;
    this.position = position;
  }

  /** The update for content that cannot contain an object or array that one of the updates changes. */
  public static InsertIntoArrayOp ofUnrelated(final Array target, final Sequence source, final int position) {
    return new Unrelated(target, source, position);
  }

  @Override
  public boolean isUnrelated() {
    return false;
  }

  /** A class of its own, because a field would make each update larger. */
  private static final class Unrelated extends InsertIntoArrayOp {
    Unrelated(final Array target, final Sequence source, final int position) {
      super(target, source, position);
    }

    @Override
    public boolean isUnrelated() {
      return true;
    }
  }

  @Override
  public Array getTarget() {
    return target;
  }

  @Override
  public void apply() {
    if (position == -1) {
      target.append(source);
    } else {
      target.insert(position, source);
    }
  }

  @Override
  public int getPosition() {
    return position;
  }

  @Override
  public Sequence getContent() {
    return source;
  }

  @Override
  public void setContent(Sequence content) {
    source = content;
  }

  @Override
  public OpType getType() {
    return OpType.INSERT_INTO;
  }
}
