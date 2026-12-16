package moaon.backend.member.service;

import lombok.RequiredArgsConstructor;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.member.Member;
import moaon.backend.member.dto.LoginStatusResponse;
import moaon.backend.member.MemberRepository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final JwtTokenService jwtTokenService;

    public Member getUserByToken(String token) {
        jwtTokenService.validateToken(token);

        Long memberId = jwtTokenService.extractMemberId(token);
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.UNAUTHORIZED_MEMBER));
    }

    public LoginStatusResponse checkLogin(String token) {
        try {
            Member member = getUserByToken(token);
            return LoginStatusResponse.withMember(member);

        } catch (CustomException e) {
            return LoginStatusResponse.notLoggedIn();
        }
    }
}
