package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object ChatsHomeRoute

@Serializable
object StoriesRoute

@Serializable
object CallsRoute

@Serializable
object ExploreRoute

@Serializable
object SettingsRoute

@Serializable
data class ConversationRoute(val convId: String)

@Serializable
data class GroupInfoRoute(val convId: String)

@Serializable
object GlobalSearchRoute

@Serializable
object AiAssistantRoute
