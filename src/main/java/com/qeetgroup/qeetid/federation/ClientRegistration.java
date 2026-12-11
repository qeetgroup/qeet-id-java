package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An RFC 7591 registration: a public client. There is no registration access token.
 *
 * @param clientId the client ID, starting with {@code qdc_}
 * @param clientIdIssuedAt when it was issued, in seconds since the epoch
 * @param clientName its name
 * @param redirectUris where codes may be sent
 * @param grantTypes {@code authorization_code}, and {@code refresh_token} when asked
 * @param responseTypes {@code code}
 * @param tokenEndpointAuthMethod {@code none}
 * @param scope the scopes kept, space-separated
 * @param softwareId the software's id
 * @param softwareVersion the software's version
 */
public record ClientRegistration(
    @JsonProperty("client_id") String clientId,
    @JsonProperty("client_id_issued_at") long clientIdIssuedAt,
    @JsonProperty("client_name") @Nullable String clientName,
    @JsonProperty("redirect_uris") List<String> redirectUris,
    @JsonProperty("grant_types") List<String> grantTypes,
    @JsonProperty("response_types") List<String> responseTypes,
    @JsonProperty("token_endpoint_auth_method") String tokenEndpointAuthMethod,
    @Nullable String scope,
    @JsonProperty("software_id") @Nullable String softwareId,
    @JsonProperty("software_version") @Nullable String softwareVersion) {}
