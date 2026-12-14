package app.socialos.data

class MessageRepository(private val dao: MessageDao) {
    suspend fun save(message: SocialMessage) = dao.insert(message)
    suspend fun latest(): List<SocialMessage> = dao.latest()
}
