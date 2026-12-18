/**
 * Code shared by two or more PersonalID features, and infrastructure shared with Connect, in
 * sub-packages: {@code ui} (with {@code base}), {@code session}, {@code model}, {@code auth},
 * {@code db}, {@code network} (with {@code base} and {@code parser}), {@code workers} and
 * {@code utils}. New PersonalID code must not import Connect code; PersonalID classes still under
 * org.commcare.connect until they move are the exception.
 */
package org.commcare.personalId.core;
