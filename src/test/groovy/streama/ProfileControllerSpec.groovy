package streama

import grails.plugin.springsecurity.SpringSecurityService
import grails.test.mixin.Mock
import grails.test.mixin.TestFor
import spock.lang.Specification

@TestFor(ProfileController)
@Mock([Profile, User, Role, UserRole])
class ProfileControllerSpec extends Specification {

  User owner
  User other
  Profile ownProfile
  Profile otherProfile

  def setup() {
    owner = new User(username: 'owner', enabled: true)
    owner.password = 'owner-original'
    owner.save(flush: true, failOnError: true)
    other = new User(username: 'other', enabled: true)
    other.password = 'other-original'
    other.save(flush: true, failOnError: true)
    ownProfile = new Profile(profileName: 'own', user: owner).save(flush: true, failOnError: true)
    otherProfile = new Profile(profileName: 'theirs', user: other).save(flush: true, failOnError: true)
    signInAs(owner)
  }

  private void signInAs(User user) {
    controller.springSecurityService = Stub(SpringSecurityService) {
      getCurrentUser() >> user
    }
  }

  void "update refuses a profile of another user and leaves it unchanged"() {
    when:
    request.method = 'PUT'
    request.json = [id: otherProfile.id, profileName: 'renamed']
    controller.update()
    otherProfile.refresh()

    then:
    status == 403
    otherProfile.profileName == 'theirs'
  }

  void "update changes only the profile's own fields, never its owner or a nested user"() {
    when:
    request.method = 'PUT'
    request.json = [id: ownProfile.id, profileName: 'renamed', isChild: true,
                    user: [id: other.id, password: 'changed', username: 'changed']]
    controller.update()
    ownProfile.refresh()
    other.refresh()

    then:
    status == 200
    ownProfile.profileName == 'renamed'
    ownProfile.isChild
    ownProfile.user.id == owner.id
    other.password == 'other-original'
    other.username == 'other'
  }

  void "save creates the profile for the current user"() {
    when:
    request.method = 'POST'
    request.json = [profileName: 'second', profileLanguage: 'de']
    controller.save()

    then:
    status == 201
    Profile.findByProfileName('second').user.id == owner.id
  }

  void "save refuses a profile for another user unless the caller is an admin"() {
    when:
    request.method = 'POST'
    request.json = [profileName: 'planted', user: [id: other.id, password: 'changed']]
    controller.save()
    other.refresh()

    then:
    status == 403
    !Profile.findByProfileName('planted')
    other.password == 'other-original'
  }

  void "an admin can create the first profile of another user, without touching that user"() {
    given:
    Role adminRole = new Role(authority: 'ROLE_ADMIN').save(flush: true, failOnError: true)
    new UserRole(user: owner, role: adminRole).save(flush: true, failOnError: true)

    when:
    request.method = 'POST'
    request.json = [profileName: 'other', user: [id: other.id, password: 'changed']]
    controller.save()
    other.refresh()

    then:
    status == 201
    Profile.findAllByProfileName('other')*.user*.id == [other.id]
    other.password == 'other-original'
  }

  void "delete refuses a profile of another user"() {
    when:
    request.method = 'DELETE'
    params.id = otherProfile.id
    controller.delete()
    otherProfile.refresh()

    then:
    status == 403
    !otherProfile.isDeleted
  }

  void "delete marks an own profile as deleted"() {
    when:
    request.method = 'DELETE'
    params.id = ownProfile.id
    controller.delete()
    ownProfile.refresh()

    then:
    status == 204
    ownProfile.isDeleted
  }

  void "show refuses a profile of another user"() {
    when:
    params.id = otherProfile.id
    controller.show()

    then:
    status == 403
  }

  void "index lists only the current user's profiles"() {
    when:
    request.format = 'json'
    controller.index(100)

    then:
    status == 200
    response.json*.id == [ownProfile.id]
  }
}
