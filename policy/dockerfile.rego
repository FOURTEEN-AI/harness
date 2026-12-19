# Policy for the Dockerfile (conftest parses it into a list of instructions).
package dockerfile

import rego.v1

# The base image is pinned by digest, so a rebuild gets the image that was scanned.
deny contains msg if {
	some instruction in input
	instruction.Cmd == "from"
	image := instruction.Value[0]
	image != "scratch"
	not contains(image, "@sha256:")
	msg := sprintf("base image %q is not pinned by digest", [image])
}

deny contains msg if {
	not has_user
	msg := "no USER instruction: the container would run as root"
}

deny contains msg if {
	some instruction in input
	instruction.Cmd == "user"
	instruction.Value[0] in {"root", "0"}
	msg := "the container must not run as root"
}

has_user if {
	some instruction in input
	instruction.Cmd == "user"
}
