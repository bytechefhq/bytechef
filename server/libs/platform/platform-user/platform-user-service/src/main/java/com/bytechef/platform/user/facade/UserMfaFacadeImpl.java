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

package com.bytechef.platform.user.facade;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.MfaSetupDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.TotpLockedException;
import com.bytechef.platform.user.service.UserService;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCoordinator
public class UserMfaFacadeImpl implements UserMfaFacade {

    private final PasswordEncoder passwordEncoder;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public UserMfaFacadeImpl(PasswordEncoder passwordEncoder, UserService userService) {
        this.passwordEncoder = passwordEncoder;
        this.userService = userService;
    }

    @Override
    public void disableMfa(String code, String password) {
        User user = getCurrentUser();

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new AccountResourceException("Invalid password", AccountErrorType.INVALID_PASSWORD);
        }

        verifyTotpCode(user, code);

        userService.disableTotp(user.getLogin());
    }

    @Override
    public void enableMfa(String code) {
        User user = getCurrentUser();

        verifyTotpCode(user, code);

        userService.enableTotp(user.getLogin());
    }

    @Override
    public boolean isMfaEnabled() {
        User user = getCurrentUser();

        return user.isTotpEnabled();
    }

    @Override
    public MfaSetupDTO setupMfa() {
        User user = getCurrentUser();

        String secret = userService.generateTotpSecret(user.getLogin());

        QrData qrData = new QrData.Builder()
            .issuer("ByteChef")
            .label(user.getEmail())
            .secret(secret)
            .build();

        try {
            ZxingPngQrGenerator qrGenerator = new ZxingPngQrGenerator();

            byte[] imageData = qrGenerator.generate(qrData);

            String qrCodeDataUrl = "data:" + qrGenerator.getImageMimeType() + ";base64," +
                EncodingUtils.base64EncodeToString(imageData);

            return new MfaSetupDTO(qrCodeDataUrl, secret);
        } catch (Exception exception) {
            throw new AccountResourceException(
                "Failed to generate QR code", AccountErrorType.QR_CODE_GENERATION_FAILED);
        }
    }

    private User getCurrentUser() {
        return userService.fetchCurrentUser()
            .orElseThrow(() -> new AccountResourceException(
                "User could not be found", AccountErrorType.USER_NOT_FOUND));
    }

    private void verifyTotpCode(User user, String code) {
        boolean valid;

        try {
            valid = userService.verifyTotpCode(user.getLogin(), code);
        } catch (TotpLockedException totpLockedException) {
            throw new AccountResourceException(totpLockedException.getMessage(), AccountErrorType.TOTP_LOCKED);
        }

        if (!valid) {
            throw new AccountResourceException("Invalid TOTP code", AccountErrorType.INVALID_TOTP_CODE);
        }
    }
}
