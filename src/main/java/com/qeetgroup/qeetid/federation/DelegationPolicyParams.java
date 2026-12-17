package com.qeetgroup.qeetid.federation;

import com.qeetgroup.qeetid.Params;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A whole new delegation policy. */
public final class DelegationPolicyParams extends Params {
  private DelegationPolicyParams(Builder builder) {
    super(builder);
  }

  /**
   * Starts building {@link DelegationPolicyParams}.
   *
   * @return a builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link DelegationPolicyParams}. */
  public static final class Builder extends Params.Builder<DelegationPolicyParams, Builder> {
    private Builder() {}

    /**
     * How many exchanges deep a token may be, 1 to 5. Required.
     *
     * @param maxDepth the value
     * @return this builder
     */
    public Builder maxDepth(int maxDepth) {
      return set("max_depth", maxDepth);
    }

    /**
     * The only scopes a delegated token may hold; null for no list, empty to delegate none.
     *
     * @param scopes the value
     * @return this builder
     */
    public Builder scopes(@Nullable List<String> scopes) {
      return set("scopes", scopes);
    }

    /**
     * Who may act; left out, the default (any actor for any member).
     *
     * @param mayAct the value
     * @return this builder
     */
    public Builder mayAct(MayAct mayAct) {
      return set("may_act", nonNull(mayAct, "mayAct"));
    }

    @Override
    public DelegationPolicyParams build() {
      require("max_depth", "maxDepth");
      return new DelegationPolicyParams(this);
    }
  }
}
