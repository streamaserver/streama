package streama
import grails.plugin.springsecurity.annotation.Secured
import static org.springframework.http.HttpStatus.*
import grails.transaction.Transactional
@Secured(['IS_AUTHENTICATED_REMEMBERED'])
@Transactional(readOnly = true)
class ProfileController {

  // Only the profile's own fields come from the client. Binding the whole body would also bind the nested
  // user, and with it the password of whichever account the client names.
  static final List<String> BINDABLE_FIELDS = ['profileName', 'profileLanguage', 'isChild', 'avatarColor'].asImmutable()

  static responseFormats = ['json', 'xml']
  static allowedMethods = [save: "POST", update: "PUT", delete: "DELETE"]
  def springSecurityService

  def index(Integer max) {
    params.max = Math.min(max ?: 10, 100)
    User currentUser = springSecurityService.currentUser
    respond Profile.findAllByUser(currentUser, params), model:[profileCount: Profile.countByUser(currentUser)]
  }

  def show() {
    Profile profile = Profile.get(params.long('id'))
    if (profile == null) {
      render status: NOT_FOUND
      return
    }
    if (!isOwnedByCurrentUser(profile)) {
      render status: FORBIDDEN
      return
    }
    respond profile
  }

  @Transactional
  def save() {
    def data = request.JSON
    User currentUser = springSecurityService.currentUser
    User owner = currentUser

    // Admins create the first profile of a user they just created; everyone else only for themselves.
    Long requestedOwnerId = data?.user?.id as Long
    if (requestedOwnerId && requestedOwnerId != currentUser.id) {
      if (!isAdmin(currentUser)) {
        render status: FORBIDDEN
        return
      }
      owner = User.get(requestedOwnerId)
      if (owner == null) {
        render status: NOT_FOUND
        return
      }
    }

    Profile profile = new Profile(user: owner)
    bindData(profile, data, [include: BINDABLE_FIELDS])
    if (!profile.validate()) {
      transactionStatus.setRollbackOnly()
      respond profile.errors
      return
    }
    profile.save()
    respond profile, [status: CREATED]
  }

  @Transactional
  def update() {
    Profile profile = Profile.get(request.JSON?.optLong('id'))
    if (profile == null) {
      render status: NOT_FOUND
      return
    }
    if (!isOwnedByCurrentUser(profile)) {
      render status: FORBIDDEN
      return
    }

    bindData(profile, request.JSON, [include: BINDABLE_FIELDS])
    if (!profile.validate()) {
      transactionStatus.setRollbackOnly()
      respond profile.errors
      return
    }
    profile.save()
    respond profile, [status: OK]
  }

  @Transactional
  def delete() {
    Profile profile = Profile.get(params.long('id'))
    if (profile == null) {
      render status: NOT_FOUND
      return
    }
    if (!isOwnedByCurrentUser(profile)) {
      render status: FORBIDDEN
      return
    }

    profile.isDeleted = true
    profile.save()

    render status: NO_CONTENT
  }

  @Transactional
  def getUserProfiles() {
    def result = Profile.where {
      user == springSecurityService.getCurrentUser()
      isDeleted != true
    }.list()
    respond(result, [status: OK])
  }

  private boolean isOwnedByCurrentUser(Profile profile) {
    profile.user?.id == springSecurityService.currentUser?.id
  }

  private static boolean isAdmin(User user) {
    user.authorities.any { it.authority == 'ROLE_ADMIN' }
  }
}
