package streama

import org.grails.web.util.WebUtils

import static java.util.UUID.randomUUID

class User {

	transient springSecurityService
	transient settingsService

	Date dateCreated
	Date lastUpdated
  boolean deleted = false

	String username
	String password

	boolean enabled = false
	boolean accountExpired
	boolean accountLocked
	boolean passwordExpired
	boolean invitationSent = false
	boolean pauseVideoOnClick = true
	String uuid
	String language = 'en'
  String fullName
  Integer amountOfMediaEntries
  String passwordResetToken
  Date passwordResetExpiry

	static transients = ['springSecurityService']

  static hasMany = [favoriteGenres: Genre, profiles: Profile]

	static constraints = {
		username blank: false, unique: true
		// Credentials are never data-bound, every place that sets them does it explicitly. A user nested in a
		// request body (for example on a profile or a viewing status) can then not change them.
		password blank: false, bindable: false
		uuid bindable: false
		dateCreated nullable: true
		lastUpdated nullable: true
		passwordResetToken nullable: true, bindable: false
		passwordResetExpiry nullable: true, bindable: false
	}

	static mapping = {
		password column: '`password`'
		cache true
	}

	Set<Role> getAuthorities() {
		UserRole.findAllByUser(this).collect { it.role }
	}

	def beforeInsert() {
		if(!password){
			password  = randomUUID() as String
		}

		encodePassword()
	}

	def beforeUpdate() {
		if (isDirty('password')) {
			encodePassword()
		}
	}

	def getInvitationLink(){
		if(invitationSent && uuid){
			return settingsService.baseUrl +  "/invite?uuid=${uuid}"
		}
	}

	protected void encodePassword() {
		password = springSecurityService?.passwordEncoder ? springSecurityService.encodePassword(password) : password
	}

  static Profile getProfileFromRequest(){
    def request = WebUtils.retrieveGrailsWebRequest()?.getCurrentRequest()
    if(!request){
      return
    }
    def profileId = request.getHeader("profileId")
    def currentProfile = Profile.get(profileId)

    return currentProfile
  }
}
