package ua.epicmoment

import android.service.notification.NotificationListenerService

/**
 * Порожній навмисно. Android дозволяє бачити чужі медіасеанси лише тому, хто має доступ
 * до сповіщень. Самих сповіщень застосунок не читає: у маніфесті всі їх види вимкнено.
 */
class SessionAccess : NotificationListenerService()
